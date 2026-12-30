package com.foresight.service;

import com.foresight.config.JsonCodec;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.rule.RuleEngine;
import com.foresight.engine.sanming.SanmingEngine;
import com.foresight.entity.BaziProfile;
import com.foresight.entity.FortuneRecord;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.BaziProfileRepository;
import com.foresight.repository.FortuneRecordRepository;
import com.foresight.security.Caller;
import com.foresight.security.Tokens;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class ReadingService {
    private final FortuneRecordRepository repo;
    private final BaziProfileRepository profileRepo;
    private final ProfileService profiles;
    private final ChartService charts;
    private final RuleEngine rules;
    private final JsonCodec json;
    private final com.foresight.quota.ReadingPass passes;
    private final SanmingEngine sanmingEngine;
    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final RecordQuota recordQuota;
    private final com.foresight.admin.ContentSwitchService content;

    public ReadingService(FortuneRecordRepository repo, BaziProfileRepository profileRepo, ProfileService profiles,
                          ChartService charts, RuleEngine rules, JsonCodec json, SanmingEngine sanmingEngine,
                          org.springframework.jdbc.core.JdbcTemplate db, com.foresight.quota.ReadingPass passes, RecordQuota recordQuota, com.foresight.admin.ContentSwitchService content) {
        this.content = content;
        this.recordQuota = recordQuota;
        this.sanmingEngine = sanmingEngine; this.db = db; this.passes = passes;
        this.repo = repo; this.profileRepo = profileRepo; this.profiles = profiles; this.charts = charts; this.rules = rules; this.json = json;
    }

    /** 规范化后的出生信息与排盘选项，去掉不影响计算的出生地。 */
    public ChartService.Computed input(Caller c, Long profileId, BirthInput birth, ChartOptions options) {
        if (birth != null) {
            if (profileId != null) profiles.owned(c, profileId);
            return charts.canonical(birth, charts.options(c, options));
        }
        if (profileId == null) throw ApiException.invalid("birth", "请提供出生信息或档案");
        BaziProfile p = profiles.owned(c, profileId);
        ChartOptions o = options == null ? profiles.optionsOf(p) : charts.options(c, options);
        return charts.canonical(profiles.birthOf(p), o);
    }

    private static Integer year(Topic t, Integer y) {
        if (t == Topic.TIAO_HOU && y != null) {
            ChartEngine.checkYear(y, "targetYear");
            return y;
        }
        if (t != Topic.YEAR) return null;
        if (y == null) throw ApiException.invalid("targetYear", "流年运势需要提供目标年份");
        ChartEngine.checkYear(y, "targetYear");
        return y;
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Responses.ReadingResult create(Caller c, Requests.Reading req) {
        Topic t = Topic.parse(req.topic());
        Integer y = year(t, req.targetYear());
        ChartService.Computed in = input(c, req.profileId(), req.birth(), req.options());
        com.foresight.output.ContentFilter filter = content.filter(c);
        Report report = filter.apply(rules.report(in.chart(), t, in.options().school(), y, t == Topic.DECADE ? req.decadeIndex() : null,
                Boolean.TRUE.equals(req.includeSanming())));
        LocalDateTime now = Times.now();
        Saved sv = shouldSave(c, req.save()) ? writer(c, req.profileId(), in, now, filter.state()).save(report) : new Saved(null, in.chart(), report);
        return new Responses.ReadingResult(sv.id(), sv.id() != null, sv.chart(), sv.report(), Times.format(now));
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Responses.BatchResult batch(Caller c, Requests.BatchReading req) {
        if (req.topics() == null || req.topics().isEmpty()) throw ApiException.invalid("topics", "请选择专项");
        if (req.topics().size() > Topic.values().length) throw ApiException.invalid("topics", "专项数量过多");
        List<Topic> ts = new ArrayList<>(new LinkedHashSet<>(req.topics().stream().map(Topic::parse).toList()));
        ts.forEach(t -> year(t, req.targetYear()));
        ChartService.Computed in = input(c, req.profileId(), req.birth(), req.options());
        LocalDateTime now = Times.now();
        List<Report> reports = new ArrayList<>();
        com.foresight.output.ContentFilter filter = content.filter(c);
        for (Topic t : ts) reports.add(filter.apply(rules.report(in.chart(), t, in.options().school(), year(t, req.targetYear()),
                t == Topic.DECADE ? req.decadeIndex() : null, Boolean.TRUE.equals(req.includeSanming()))));
        Writer w = shouldSave(c, req.save()) ? writer(c, req.profileId(), in, now, filter.state()) : null;
        Chart chart = in.chart();
        boolean reused = false;
        List<Responses.BatchItem> out = new ArrayList<>();
        for (Report r : reports) {
            Saved sv = w == null ? new Saved(null, in.chart(), r) : w.save(r);
            if (!reused && sv.chart() != in.chart()) { chart = sv.chart(); reused = true; }
            out.add(new Responses.BatchItem(sv.id(), sv.id() != null, sv.report()));
        }
        return new Responses.BatchResult(chart, out);
    }

    /** 《三命通会》独立推算，只读不落库。 */
    @Transactional(readOnly = true)
    public Sanming sanming(Caller c, Requests.SanmingReading req) {
        List<String> modules = SanmingEngine.normalizeModules(req.modules());
        Chart chart;
        if (req.chartId() != null) {
            if (req.profileId() != null || req.birth() != null) throw ApiException.invalid("chartId", "chartId 不能与 profileId 或 birth 同时提供");
            chart = json.read(owned(c, req.chartId()).getChartJson(), Chart.class);
        } else {
            if (req.profileId() == null && req.birth() == null) throw ApiException.invalid("chartId", "请提供命盘记录 chartId");
            chart = input(c, req.profileId(), req.birth(), req.options()).chart();
        }
        return content.apply(c, sanmingEngine.evaluate(chart, modules));
    }

    private static boolean shouldSave(Caller c, Boolean save) { return !c.isAnonymous() && !Boolean.FALSE.equals(save); }

    private record Saved(Long id, Chart chart, Report report) {}

    private static boolean freePass(Caller c, String fingerprint, com.foresight.quota.ReadingPass passes) {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sa)) return false;
        String pass = sa.getRequest().getHeader(com.foresight.quota.ReadingGate.PASS_HEADER);
        if (com.foresight.quota.ReadingPass.expiry(pass) == null) return false;
        String dev = com.foresight.quota.ReadingGate.device(sa.getRequest());
        String owner = c.isUser() ? "u:" + c.userId()
                : dev != null ? "d:" + dev.toLowerCase(Locale.ROOT)
                : "i:" + com.foresight.quota.QuotaService.ipBucket(com.foresight.security.ClientIpResolver.resolve(sa.getRequest()));
        return passes.valid(pass, owner, fingerprint);
    }

    /** 去重键：续看凭证的命盘指纹加专题参数与内容开关状态，开关变化后不复用旧结果。 */
    static String dedupeKey(String fingerprint, Report r, String contentState) {
        Integer decade = r.decadeInfo() == null ? null : r.decadeInfo().index();
        return com.foresight.quota.InviteCodes.sha256(String.join("|", contentState.isEmpty() ? "v1" : "v1:" + contentState, r.topic().name(), String.valueOf(r.targetYear()),
                String.valueOf(decade), String.valueOf(r.sanming() != null), String.valueOf(r.childrenSchool()), fingerprint));
    }

    private static int bytes(String s) { return s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length; }

    private Writer writer(Caller c, Long profileId, ChartService.Computed in, LocalDateTime now, String state) {
        return new Writer(c, profileId, in, now, state);
    }

    /**
     * 一次请求内的记录写入。凭有效续看凭证免扣时复用同键记录，并返回库中内容，保证所见与所存一致。
     * 超出上限时照常返回结果但不落库（recordId 为 null，saved 为 false）。
     */
    private final class Writer {
        private final Caller c;
        private final Long profileId;
        private final ChartService.Computed in;
        private final LocalDateTime now;
        private final String fingerprint, inputJson, chartJson, state;
        private final int baseBytes;
        private final boolean free;
        private final RecordQuota.Usage usage;

        Writer(Caller c, Long profileId, ChartService.Computed in, LocalDateTime now, String state) {
            this.state = state;
            this.c = c; this.profileId = profileId; this.in = in; this.now = now;
            fingerprint = com.foresight.quota.ReadingPass.fingerprint(in.chart());
            free = freePass(c, fingerprint, passes);
            inputJson = json.write(new Requests.Calculate(in.birth(), in.options()));
            chartJson = json.write(in.chart());
            baseBytes = bytes(inputJson) + bytes(chartJson);
            usage = recordQuota.lock(c);
        }

        Saved save(Report r) {
            if (usage == null) return new Saved(null, in.chart(), r);
            String key = dedupeKey(fingerprint, r, state);
            if (free) {
                Saved old = existing(key, r);
                if (old != null) return old;
            }
            String reportJson = json.write(r);
            int size = baseBytes + bytes(reportJson);
            if (!usage.reserve(size, !free)) return new Saved(null, in.chart(), r);
            FortuneRecord f = new FortuneRecord();
            f.setUserId(c.userId());
            f.setGuestSessionId(c.guestId());
            f.setProfileId(profileId);
            f.setTopic(r.topic());
            f.setTargetYear(r.targetYear());
            f.setChildrenSchool(r.childrenSchool());
            f.setGender(in.birth().gender());
            f.setInputJson(inputJson);
            f.setPillarsText(in.chart().pillarsText());
            f.setChartJson(chartJson);
            f.setReportJson(reportJson);
            String s = r.summary().text();
            f.setSummaryText(s.length() > 500 ? s.substring(0, 500) : s);
            f.setRuleSetVersion(r.ruleSetVersion());
            f.setCreatedAt(now);
            f.setDedupeKey(key);
            f.setStoredBytes(size);
            return new Saved(repo.save(f).getId(), in.chart(), r);
        }

        private Saved existing(String key, Report r) {
            String w = RecordQuota.where(c);
            List<Object> args = new ArrayList<>(List.of(RecordQuota.owner(c), key, r.topic().name(), in.chart().pillarsText(), r.childrenSchool().name()));
            // dedupe_key 为空的是 V52 之前的记录，取出后现算
            String sql = "select id, dedupe_key, chart_json, report_json from fortune_records where " + w
                    + " and (dedupe_key = ? or (dedupe_key is null and topic = ? and pillars_text = ? and children_school = ? and "
                    + (r.targetYear() == null ? "target_year is null" : "target_year = ?") + ")) order by id desc limit 200";
            if (r.targetYear() != null) args.add(r.targetYear());
            List<Saved> found = db.query(sql, (rs, n) -> {
                try {
                    Chart ch = json.read(rs.getString("chart_json"), Chart.class);
                    Report rep = content.apply(c, json.read(rs.getString("report_json"), Report.class));
                    if (rs.getString("dedupe_key") == null
                            && !key.equals(dedupeKey(com.foresight.quota.ReadingPass.fingerprint(ch), rep, state))) return null;
                    return new Saved(rs.getLong("id"), ch, rep);
                } catch (RuntimeException e) {
                    return null;
                }
            }, args.toArray());
            return found.stream().filter(Objects::nonNull).findFirst().orElse(null);
        }
    }

    @Transactional(readOnly = true)
    public PageResult<Responses.ReadingItem> list(Caller c, String topic, Long profileId, Boolean favorite, String from, String to, String keyword, Integer page, Integer size) {
        c.requireOwner();
        if (keyword != null && keyword.trim().length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
        if (from != null && from.length() > 40) throw ApiException.invalid("from", "起始时间参数过长");
        if (to != null && to.length() > 40) throw ApiException.invalid("to", "结束时间参数过长");
        Topic t = topic == null || topic.isBlank() ? null : Topic.parse(topic);
        LocalDateTime start = bound(from, "from", false), end = bound(to, "to", true);
        var pr = Paging.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<FortuneRecord> res = repo.findAll((root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(c.isUser() ? cb.equal(root.get("userId"), c.userId()) : cb.equal(root.get("guestSessionId"), c.guestId()));
            if (t != null) ps.add(cb.equal(root.get("topic"), t));
            if (profileId != null) ps.add(cb.equal(root.get("profileId"), profileId));
            if (favorite != null) ps.add(cb.equal(root.get("favorite"), favorite));
            if (start != null) ps.add(cb.greaterThanOrEqualTo(root.get("createdAt"), start));
            if (end != null) ps.add(cb.lessThanOrEqualTo(root.get("createdAt"), end));
            if (keyword != null && !keyword.isBlank()) {
                String kw = keyword.trim();
                String k = "%" + kw.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                var sub = q.subquery(Long.class);
                var p = sub.from(BaziProfile.class);
                sub.select(p.get("id")).where(
                        c.isUser() ? cb.equal(p.get("userId"), c.userId()) : cb.equal(p.get("guestSessionId"), c.guestId()),
                        cb.or(cb.like(p.get("name"), k, '!'), cb.like(p.get("remark"), k, '!')));
                List<Predicate> any = new ArrayList<>();
                any.add(root.get("profileId").in(sub));
                any.add(cb.like(root.get("pillarsText"), k, '!'));
                any.add(cb.like(root.get("summaryText"), k, '!'));
                List<Topic> matched = Arrays.stream(Topic.values())
                        .filter(x -> x.label.contains(kw) || x.name().equalsIgnoreCase(kw)).toList();
                if (!matched.isEmpty()) any.add(root.get("topic").in(matched));
                ps.add(cb.or(any.toArray(Predicate[]::new)));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        }, pr);
        Set<Long> pids = new HashSet<>();
        res.forEach(r -> { if (r.getProfileId() != null) pids.add(r.getProfileId()); });
        Map<Long, String> names = new HashMap<>();
        profileRepo.findAllById(pids).forEach(p -> names.put(p.getId(), p.getName()));
        // 摘要在保存时生成，读取时按当前访问者的有效隐藏集合重新过滤对应报告，避免摘要露出未开放内容
        com.foresight.output.ContentFilter filter = content.filter(c);
        List<Responses.ReadingItem> list = res.getContent().stream().map(r -> new Responses.ReadingItem(r.getId(), r.getTopic(), r.getTopic().label,
                r.getTargetYear(), r.getChildrenSchool(), r.getProfileId(), r.getProfileId() == null ? null : names.get(r.getProfileId()),
                r.getPillarsText(), visibleSummary(filter, r), r.getFavorite(), Times.format(r.getCreatedAt()))).toList();
        return new PageResult<>(list, pr.getPageNumber() + 1, pr.getPageSize(), res.getTotalElements());
    }

    private String visibleSummary(com.foresight.output.ContentFilter filter, FortuneRecord r) {
        if (!filter.active() || r.getSummaryText() == null) return r.getSummaryText();
        try {
            Report stored = json.read(r.getReportJson(), Report.class);
            Report shown = filter.apply(stored);
            if (shown == stored || shown.summary() == null || stored.summary() == null) return r.getSummaryText();
            String before = stored.summary().text(), after = shown.summary().text();
            if (before == null || after == null || before.equals(after)) return r.getSummaryText();
            return r.getSummaryText().equals(before) || r.getSummaryText().equals(cut500(before)) ? cut500(after) : after;
        } catch (RuntimeException e) {
            return com.foresight.output.ContentFilter.HIDDEN;
        }
    }

    private static String cut500(String s) { return s.length() > 500 ? s.substring(0, 500) : s; }

    private static LocalDateTime bound(String s, String field, boolean end) {
        if (s == null || s.isBlank()) return null;
        try {
            if (s.length() == 10) {
                LocalDate d = LocalDate.parse(s);
                DateBounds.check(d, field);
                return end ? d.atTime(23, 59, 59) : d.atStartOfDay();
            }
            if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}:\\d{2}$")) return DateBounds.check(OffsetDateTime.parse(s).withOffsetSameInstant(Times.BEIJING).toLocalDateTime(), field);
            return DateBounds.check(LocalDateTime.parse(s), field);
        } catch (java.time.DateTimeException e) {
            throw ApiException.invalid(field, field + " 日期格式错误或超出范围");
        }
    }

    private FortuneRecord owned(Caller c, Long id) {
        c.requireOwner();
        FortuneRecord r = repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "记录不存在"));
        c.checkOwner(r.getUserId(), r.getGuestSessionId());
        return r;
    }

    @Transactional(readOnly = true)
    public Responses.ReadingDetail get(Caller c, Long id) {
        FortuneRecord r = owned(c, id);
        Requests.Calculate in = json.read(r.getInputJson(), Requests.Calculate.class);
        Report stored = content.apply(c, json.read(r.getReportJson(), Report.class));
        return new Responses.ReadingDetail(r.getId(), true, json.read(r.getChartJson(), Chart.class), stored,
                Times.format(r.getCreatedAt()), r.getFavorite(), r.getShareToken(), in.birth(), in.options(), r.getProfileId());
    }

    /** 按原输入重排命盘，用于校验同一命盘；历史输入无法重排时退回快照。 */
    public Chart chartFor(Responses.ReadingDetail d) {
        try {
            if (d.birth() != null && d.options() != null) return charts.compute(d.birth(), d.options()).chart();
        } catch (RuntimeException e) { /* 退回快照 */ }
        return d.chart();
    }

    /** 本次三命请求对应的命盘。 */
    @Transactional(readOnly = true)
    public Chart sanmingChart(Caller c, Requests.SanmingReading req) {
        return input(c, req.profileId(), req.birth(), req.options()).chart();
    }

    @Transactional
    public void delete(Caller c, Long id) {
        FortuneRecord r = owned(c, id);
        db.update("update reading_history set record_id = null where record_id = ?", r.getId());
        repo.delete(r);
    }

    @Transactional
    public Responses.Favorite favorite(Caller c, Long id, boolean fav) {
        c.requireUser();
        FortuneRecord r = owned(c, id);
        r.setFavorite(fav);
        return new Responses.Favorite(fav);
    }

    @Transactional
    public Responses.ShareLink share(Caller c, Long id, boolean showBirth) {
        c.requireUser();
        FortuneRecord r = owned(c, id);
        if (r.getShareToken() == null) r.setShareToken(Tokens.next("s_"));
        r.setShareShowBirth(showBirth);
        return new Responses.ShareLink(r.getShareToken(), "/share/" + r.getShareToken());
    }

    @Transactional
    public void unshare(Caller c, Long id) {
        c.requireUser();
        FortuneRecord r = owned(c, id);
        r.setShareToken(null);
        r.setShareShowBirth(false);
    }

    @Transactional(readOnly = true)
    public Responses.Shared shared(String token) {
        FortuneRecord r = repo.findByShareToken(token).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "分享链接不存在或已取消"));
        // 所有者已注销、被禁用或不存在时，分享链接视为失效
        if (r.getUserId() != null) {
            Integer active = db.queryForObject("select count(*) from users where id = ? and cancelled = false and status = 'ACTIVE'", Integer.class, r.getUserId());
            if (active == null || active == 0) throw new ApiException(ErrorCode.NOT_FOUND, "分享链接不存在或已取消");

        }
        // 分享链接是公开链接，不绑定查看者身份，一律按匿名处理（全部受控类别隐藏）
        Chart ch = json.read(r.getChartJson(), Chart.class);
        Report rp = content.applyAnonymous(json.read(r.getReportJson(), Report.class));
        if (r.getShareShowBirth()) return new Responses.Shared(ch, rp, true);
        return new Responses.Shared(ch.withoutBirthDate(), rp.withoutBirthDate(), false);
    }
}
