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

    public ReadingService(FortuneRecordRepository repo, BaziProfileRepository profileRepo, ProfileService profiles,
                          ChartService charts, RuleEngine rules, JsonCodec json, SanmingEngine sanmingEngine,
                          org.springframework.jdbc.core.JdbcTemplate db, com.foresight.quota.ReadingPass passes) {
        this.sanmingEngine = sanmingEngine; this.db = db; this.passes = passes;
        this.repo = repo; this.profileRepo = profileRepo; this.profiles = profiles; this.charts = charts; this.rules = rules; this.json = json;
    }

    /** 规范化后的出生信息与排盘选项。 */
    public ChartService.Computed input(Caller c, Long profileId, BirthInput birth, ChartOptions options) {
        if (birth != null) {
            if (profileId != null) profiles.owned(c, profileId);
            return charts.compute(birth, charts.options(c, options));
        }
        if (profileId == null) throw ApiException.invalid("birth", "请提供出生信息或档案");
        BaziProfile p = profiles.owned(c, profileId);
        ChartOptions o = options == null ? profiles.optionsOf(p) : charts.options(c, options);
        return charts.compute(profiles.birthOf(p), o);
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

    @Transactional
    public Responses.ReadingResult create(Caller c, Requests.Reading req) {
        Topic t = Topic.parse(req.topic());
        Integer y = year(t, req.targetYear());
        ChartService.Computed in = input(c, req.profileId(), req.birth(), req.options());
        Report report = rules.report(in.chart(), t, in.options().school(), y, t == Topic.DECADE ? req.decadeIndex() : null,
                Boolean.TRUE.equals(req.includeSanming()));
        LocalDateTime now = Times.now();
        Long id = shouldSave(c, req.save()) ? save(c, req.profileId(), in, report, now) : null;
        return new Responses.ReadingResult(id, id != null, in.chart(), report, Times.format(now));
    }

    @Transactional
    public Responses.BatchResult batch(Caller c, Requests.BatchReading req) {
        if (req.topics() == null || req.topics().isEmpty()) throw ApiException.invalid("topics", "请选择专项");
        if (req.topics().size() > Topic.values().length) throw ApiException.invalid("topics", "专项数量过多");
        List<Topic> ts = new ArrayList<>(new LinkedHashSet<>(req.topics().stream().map(Topic::parse).toList()));
        ts.forEach(t -> year(t, req.targetYear()));
        ChartService.Computed in = input(c, req.profileId(), req.birth(), req.options());
        boolean save = shouldSave(c, req.save());
        LocalDateTime now = Times.now();
        List<Responses.BatchItem> out = new ArrayList<>();
        for (Topic t : ts) {
            Report r = rules.report(in.chart(), t, in.options().school(), year(t, req.targetYear()), t == Topic.DECADE ? req.decadeIndex() : null,
                    Boolean.TRUE.equals(req.includeSanming()));
            Long id = save ? save(c, req.profileId(), in, r, now) : null;
            out.add(new Responses.BatchItem(id, id != null, r));
        }
        return new Responses.BatchResult(in.chart(), out);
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
        return sanmingEngine.evaluate(chart, modules);
    }

    private static boolean shouldSave(Caller c, Boolean save) { return !c.isAnonymous() && !Boolean.FALSE.equals(save); }

    /**
     * 携带同一命盘有效续看凭证的免扣查看：若本人已有同一命盘、同一专题、同一目标年份、同一流派、同一步大运、
     * 且三命选项相同的记录，直接返回已有记录，不再新增。
     */
    private Long existingForFreePass(Caller c, ChartService.Computed in, Report r) {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sa)) return null;
        String pass = sa.getRequest().getHeader(com.foresight.quota.ReadingGate.PASS_HEADER);
        if (com.foresight.quota.ReadingPass.expiry(pass) == null) return null;
        String dev = com.foresight.quota.ReadingGate.device(sa.getRequest());
        String owner = c.isUser() ? "u:" + c.userId()
                : dev != null ? "d:" + dev.toLowerCase(java.util.Locale.ROOT)
                : "i:" + com.foresight.quota.QuotaService.ipBucket(com.foresight.security.ClientIpResolver.resolve(sa.getRequest()));
        if (!passes.valid(pass, owner, com.foresight.quota.ReadingPass.fingerprint(in.chart()))) return null;
        // chart_json 为 JSON 列，MySQL 会规范化存储内容，不能直接与序列化字符串比较；取出候选后按解析结果比较
        String sql = "select id, chart_json, report_json from fortune_records where " + (c.isUser() ? "user_id = ?" : "guest_session_id = ?")
                + " and topic = ? and pillars_text = ? and children_school = ? and " + (r.targetYear() == null ? "target_year is null" : "target_year = ?")
                + " order by id desc limit 200";
        List<Object> args = new ArrayList<>();
        args.add(c.isUser() ? c.userId() : c.guestId());
        args.add(r.topic().name());
        args.add(in.chart().pillarsText());
        args.add(r.childrenSchool().name());
        if (r.targetYear() != null) args.add(r.targetYear());
        List<Long> ids = db.query(sql, (rs, n) -> {
            try {
                if (!in.chart().equals(json.read(rs.getString("chart_json"), Chart.class))) return null;
                Report old = json.read(rs.getString("report_json"), Report.class);
                return sameVariant(old, r) ? rs.getLong("id") : null;
            } catch (RuntimeException e) {
                return null;
            }
        }, args.toArray());
        return ids.stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static boolean sameVariant(Report a, Report b) {
        Integer da = a.decadeInfo() == null ? null : a.decadeInfo().index(), db2 = b.decadeInfo() == null ? null : b.decadeInfo().index();
        return java.util.Objects.equals(da, db2) && (a.sanming() == null) == (b.sanming() == null)
                && a.childrenSchool() == b.childrenSchool();
    }

    private Long save(Caller c, Long profileId, ChartService.Computed in, Report r, LocalDateTime now) {
        Long existing = existingForFreePass(c, in, r);
        if (existing != null) return existing;
        FortuneRecord f = new FortuneRecord();
        f.setUserId(c.userId());
        f.setGuestSessionId(c.guestId());
        f.setProfileId(profileId);
        f.setTopic(r.topic());
        f.setTargetYear(r.targetYear());
        f.setChildrenSchool(r.childrenSchool());
        f.setGender(in.birth().gender());
        f.setInputJson(json.write(new Requests.Calculate(in.birth(), in.options())));
        f.setPillarsText(in.chart().pillarsText());
        f.setChartJson(json.write(in.chart()));
        f.setReportJson(json.write(r));
        String s = r.summary().text();
        f.setSummaryText(s.length() > 500 ? s.substring(0, 500) : s);
        f.setRuleSetVersion(r.ruleSetVersion());
        f.setCreatedAt(now);
        return repo.save(f).getId();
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
        List<Responses.ReadingItem> list = res.getContent().stream().map(r -> new Responses.ReadingItem(r.getId(), r.getTopic(), r.getTopic().label,
                r.getTargetYear(), r.getChildrenSchool(), r.getProfileId(), r.getProfileId() == null ? null : names.get(r.getProfileId()),
                r.getPillarsText(), r.getSummaryText(), r.getFavorite(), Times.format(r.getCreatedAt()))).toList();
        return new PageResult<>(list, pr.getPageNumber() + 1, pr.getPageSize(), res.getTotalElements());
    }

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
        return new Responses.ReadingDetail(r.getId(), true, json.read(r.getChartJson(), Chart.class), json.read(r.getReportJson(), Report.class),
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
        Chart ch = json.read(r.getChartJson(), Chart.class);
        Report rp = json.read(r.getReportJson(), Report.class);
        if (r.getShareShowBirth()) return new Responses.Shared(ch, rp, true);
        return new Responses.Shared(ch.withoutBirthDate(), rp.withoutBirthDate(), false);
    }
}
