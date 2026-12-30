package com.foresight.retention;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Times;
import com.foresight.domain.Topic;
import com.foresight.dto.*;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.output.OutputRewriter;
import com.foresight.quota.ReadingGate;
import com.foresight.security.Caller;
import com.foresight.service.ReadingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 测算历史：记录六个板块每次测算的输入摘要与结果快照。
 * 登录用户与游客都会记录，匿名调用不记录；每人最多保留 {@link #MAX_PER_OWNER} 条，超出淘汰最旧。
 * 历史只保存规范化后的输入，并限制单条与每人总字节数；免扣续看同一内容时复用已有记录。
 * 写入失败只记日志，不影响测算结果与扣次。
 */
@Service
public class HistoryService {
    private static final Logger log = LoggerFactory.getLogger(HistoryService.class);
    public static final int MAX_PER_OWNER = 500;
    public static final int MAX_INPUT_BYTES = 4 * 1024;
    public static final int MAX_SNAPSHOT_BYTES = 1024 * 1024;
    public static final long MAX_USER_BYTES = 32L * 1024 * 1024;
    public static final long MAX_GUEST_BYTES = 8L * 1024 * 1024;
    /** HEPAN（合盘）在历史中单独归类，开关跟随 BAZI 板块。 */
    public static final List<String> MODULES = List.of("BAZI", "SANMING", "QIONGTONG", "MEIHUA", "LIUYAO", "XIAOLIUREN", "HEPAN");
    public static final Map<String, String> MODULE_NAMES = Map.of(
            "BAZI", "八字", "SANMING", "三命通会", "QIONGTONG", "穷通调候",
            "MEIHUA", "梅花易数", "LIUYAO", "六爻", "XIAOLIUREN", "小六壬", "HEPAN", "合盘");

    private final JdbcTemplate db;
    private final ObjectMapper om;
    private final ReadingService readings;
    private final ReadingGate gate;
    private final com.foresight.admin.ContentSwitchService content;

    public HistoryService(JdbcTemplate db, ObjectMapper om, ReadingService readings, ReadingGate gate, com.foresight.admin.ContentSwitchService content) {
        this.content = content;        this.db = db; this.om = om; this.readings = readings; this.gate = gate;
    }

    // ---------- 自动记录 ----------

    private static boolean owned(Caller c) { return c != null && !c.isAnonymous(); }

    private static String ownerWhere(Caller c) { return c.isUser() ? "user_id = ?" : "guest_session_id = ?"; }
    private static Long ownerId(Caller c) { return c.isUser() ? c.userId() : c.guestId(); }

    private static String cut(String s, int max) {
        if (s == null) return null;
        s = s.trim();
        if (s.codePointCount(0, s.length()) <= max) return s;
        return s.substring(0, s.offsetByCodePoints(0, max - 1)) + "…";
    }

    private static String join(String sep, String... parts) {
        List<String> out = new ArrayList<>();
        for (String p : parts) if (p != null && !p.isBlank()) out.add(p.trim());
        return String.join(sep, out);
    }

    private String write(Object o) {
        try { return o == null ? null : om.writeValueAsString(o); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static int bytes(String s) { return s == null ? 0 : s.getBytes(StandardCharsets.UTF_8).length; }

    private static String sha256(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** 去掉空字段并修剪字符串两端空白。 */
    private JsonNode compact(Object o) { return compactNode(om.valueToTree(o)); }

    private static JsonNode compactNode(JsonNode n) {
        if (n.isObject()) {
            var obj = (com.fasterxml.jackson.databind.node.ObjectNode) n;
            List<String> names = new ArrayList<>();
            obj.fieldNames().forEachRemaining(names::add);
            for (String k : names) {
                JsonNode v = compactNode(obj.get(k));
                if (v == null || v.isNull() || (v.isTextual() && v.asText().isEmpty())) obj.remove(k); else obj.set(k, v);
            }
            return obj;
        }
        if (n.isTextual()) return com.fasterxml.jackson.databind.node.TextNode.valueOf(n.asText().trim());
        return n;
    }

    private Long insert(Caller c, String module, String topic, String title, String inputSummary, String resultSummary,
                        Long recordId, Object input, Object result) {
        return insert(c, module, topic, title, inputSummary, resultSummary, recordId, input, result, null, false);
    }

    /** variant 非空时生成去重键；reuse 为 true 且已有同键记录时只更新该记录。 */
    private Long insert(Caller c, String module, String topic, String title, String inputSummary, String resultSummary,
                        Long recordId, Object input, Object result, String variant, boolean reuse) {
        if (!owned(c)) return null;
        try {
            GeneratedKeyHolder kh = new GeneratedKeyHolder();
            String in = write(input);
            if (bytes(in) > MAX_INPUT_BYTES) { log.warn("skip reading history: input too large ({})", module); return null; }
            // 引文隐藏、来源改写等规则依赖 DTO 类型，必须在序列化前按测算接口同一套规则改写
            String out = write(OutputRewriter.INSTANCE.rewrite(result));
            int size = bytes(in) + bytes(out);
            if (size > MAX_SNAPSHOT_BYTES) { log.warn("skip reading history: snapshot too large ({}, {} bytes)", module, size); return null; }
            String key = variant == null ? null : sha256(module + "|" + topic + "|" + variant);
            if (reuse && key != null) {
                List<Long> same = db.queryForList("select id from reading_history where " + ownerWhere(c) + " and dedupe_key = ? order by id desc limit 1",
                        Long.class, ownerId(c), key);
                if (!same.isEmpty()) {
                    db.update("update reading_history set record_id = coalesce(?, record_id), result_json = ?, snapshot_bytes = ?, created_at = ? where id = ?",
                            recordId, out, size, Timestamp.valueOf(Times.now()), same.get(0));
                    trim(c);
                    return same.get(0);
                }
            }
            db.update(con -> {
                PreparedStatement ps = con.prepareStatement("insert into reading_history (user_id, guest_session_id, module, topic, title, "
                        + "input_summary, result_summary, record_id, input_json, result_json, created_at, dedupe_key, snapshot_bytes) values (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        new String[]{"id"});
                ps.setObject(1, c.userId());
                ps.setObject(2, c.guestId());
                ps.setString(3, module);
                ps.setString(4, cut(topic, 32));
                ps.setString(5, cut(OutputRewriter.INSTANCE.typed(title), 120));
                ps.setString(6, cut(inputSummary, 500));
                ps.setString(7, cut(OutputRewriter.INSTANCE.typed(resultSummary), 500));
                ps.setObject(8, recordId);
                ps.setString(9, in);
                ps.setString(10, out);
                ps.setTimestamp(11, Timestamp.valueOf(Times.now()));
                ps.setString(12, key);
                ps.setInt(13, size);
                return ps;
            }, kh);
            trim(c);
            Number k = kh.getKey();
            return k == null ? null : k.longValue();
        } catch (RuntimeException e) {
            log.warn("record reading history failed: {}", e.toString());
            return null;
        }
    }

    /** 超出上限时删除最旧的记录，并一并删除挂在其上的笔记。 */
    private void trim(Caller c) {
        String w = ownerWhere(c);
        Long id = ownerId(c);
        long budget = c.isUser() ? MAX_USER_BYTES : MAX_GUEST_BYTES;
        long[] tot = db.queryForObject("select count(*), coalesce(sum(snapshot_bytes), 0) from reading_history where " + w,
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, id);
        if (tot == null || (tot[0] <= MAX_PER_OWNER && tot[1] <= budget)) return;
        List<Long> old = new ArrayList<>();
        long[] left = tot.clone();
        db.query("select id, snapshot_bytes from reading_history where " + w + " order by id asc", rs -> {
            if (left[0] > MAX_PER_OWNER || (left[1] > budget && left[0] > 1)) {
                old.add(rs.getLong(1));
                left[0]--;
                left[1] -= rs.getLong(2);
            }
        }, id);
        for (Long h : old) {
            db.update("delete from user_notes where target_type = 'HISTORY' and target_id = ?", h);
            db.update("delete from reading_history where id = ?", h);
        }
    }

    private static String birthText(BirthInput b, Long profileId) {
        if (b == null) return profileId == null ? null : "档案 #" + profileId;
        String g = b.gender() == null ? null : "MALE".equals(b.gender().name()) ? "男" : "女";
        String when;
        if (b.pillars() != null) when = "八字输入";
        else if (b.solarDate() != null) when = "公历 " + b.solarDate();
        else if (b.lunarYear() != null) when = "农历 " + b.lunarYear() + "年" + (Boolean.TRUE.equals(b.lunarLeapMonth()) ? "闰" : "") + b.lunarMonth() + "月" + b.lunarDay() + "日";
        else when = null;
        String time = Boolean.TRUE.equals(b.hourUnknown()) ? "时辰不详" : b.birthTime();
        return join(" ", g, when, time);
    }

    private static String moduleOf(Topic t) { return t == Topic.TIAO_HOU ? "QIONGTONG" : "BAZI"; }

    private com.foresight.service.ChartService.Computed normalized(Caller c, Long profileId, BirthInput birth, ChartOptions options) {
        try { return readings.input(c, profileId, birth, options); }
        catch (RuntimeException e) { log.warn("normalize reading history input failed: {}", e.toString()); return null; }
    }

    public void recordReading(Caller c, Requests.Reading req, Responses.ReadingResult r) { recordReading(c, req, r, false); }

    /** freePass：本次凭续看凭证免扣，同一内容复用已有历史。 */
    public void recordReading(Caller c, Requests.Reading req, Responses.ReadingResult r, boolean freePass) {
        if (!owned(c) || r == null) return;
        var in = normalized(c, req.profileId(), req.birth(), req.options());
        if (in != null) recordBazi(c, req.profileId(), in, r, freePass);
    }

    private void recordBazi(Caller c, Long profileId, com.foresight.service.ChartService.Computed in, Responses.ReadingResult r, boolean freePass) {
        Report rep = r.report();
        Topic t = rep.topic();
        String pillars = r.chart().pillarsText();
        String topicName = t.label + (rep.targetYear() != null ? " " + rep.targetYear() : "");
        var input = new Requests.Reading(profileId, in.birth(), in.options(), t.name(), rep.targetYear(), null,
                t == Topic.DECADE && rep.decadeInfo() != null ? rep.decadeInfo().index() : null, rep.sanming() != null);
        insert(c, moduleOf(t), t.name(), join(" · ", pillars, topicName),
                join(" · ", birthText(in.birth(), profileId), topicName),
                rep.summary() == null ? null : rep.summary().text(),
                r.recordId(), compact(input), r, String.join("|", com.foresight.quota.ReadingPass.fingerprint(r.chart()), String.valueOf(rep.targetYear()),
                        String.valueOf(input.decadeIndex()), String.valueOf(input.includeSanming()), String.valueOf(rep.childrenSchool())), freePass);
    }

    public void recordBatch(Caller c, Requests.BatchReading req, Responses.BatchResult r) { recordBatch(c, req, r, false); }

    public void recordBatch(Caller c, Requests.BatchReading req, Responses.BatchResult r, boolean freePass) {
        if (!owned(c) || r == null) return;
        var in = normalized(c, req.profileId(), req.birth(), req.options());
        if (in == null) return;
        for (Responses.BatchItem item : r.results())
            recordBazi(c, req.profileId(), in,
                    new Responses.ReadingResult(item.recordId(), item.saved(), r.chart(), item.report(), Times.format(Times.now())), freePass);
    }

    public void recordSanming(Caller c, Requests.SanmingReading req, Sanming r) { recordSanming(c, req, r, false); }

    public void recordSanming(Caller c, Requests.SanmingReading req, Sanming r, boolean freePass) {
        if (!owned(c) || r == null) return;
        List<String> mods = new ArrayList<>();
        if (r.modules() != null) for (Sanming.Module m : r.modules()) mods.add(m.module());
        List<String> chosen = com.foresight.engine.sanming.SanmingEngine.normalizeModules(req.modules()).stream().sorted().toList();
        String pillars = null, variant = "chart:" + req.chartId();
        Requests.SanmingReading input;
        if (req.chartId() != null) input = new Requests.SanmingReading(req.chartId(), chosen, null, null, null);
        else {
            var in = normalized(c, req.profileId(), req.birth(), req.options());
            if (in == null) return;
            pillars = in.chart().pillarsText();
            variant = com.foresight.quota.ReadingPass.fingerprint(in.chart());
            input = new Requests.SanmingReading(null, chosen, req.profileId(), in.birth(), in.options());
        }
        insert(c, "SANMING", null, join(" · ", pillars, "三命通会"),
                join(" · ", req.chartId() != null ? "记录 #" + req.chartId() : birthText(input.birth(), req.profileId()), String.join("/", mods)),
                null, req.chartId(), compact(input), r, String.join(",", chosen) + "|" + variant, freePass);
    }

    public void recordMeihua(Caller c, Meihua.DivineRequest req, Meihua.DivineResult r) {
        if (!owned(c) || r == null) return;
        String ben = r.chart() == null || r.chart().benGua() == null ? null : r.chart().benGua().fullName();
        String bian = r.chart() == null || r.chart().bianGua() == null ? null : r.chart().bianGua().fullName();
        insert(c, "MEIHUA", r.topic() == null ? null : r.topic().name(), join(" · ", ben, r.topicTitle()),
                join(" · ", r.methodName(), r.castTime(), r.question()),
                join(" → ", ben, bian), null, compact(req), r);
    }

    public void recordLiuyao(Caller c, Liuyao.DivineRequest req, Liuyao.DivineResult r) {
        if (!owned(c) || r == null) return;
        String ben = r.benGua() == null ? null : r.benGua().fullName();
        String bian = r.bianGua() == null ? null : r.bianGua().fullName();
        insert(c, "LIUYAO", r.topic(), join(" · ", ben, r.topicTitle()),
                join(" · ", r.methodName(), r.castTime(), r.question()),
                join(" → ", ben, bian), null, compact(req), r);
    }

    private static String momentText(XiaoLiuRen.MomentInfo m) {
        if (m == null) return null;
        String lunar = m.lunarText() == null ? null : "农历" + m.lunarText();
        return join(" ", m.solarDate() == null ? null : "公历 " + m.solarDate(), lunar, m.hourName());
    }

    public void recordXiaoliuren(Caller c, XiaoLiuRen.DivineRequest req, XiaoLiuRen.DivineResult raw) {
        if (!owned(c) || raw == null) return;
        XiaoLiuRen.DivineResult r = OutputRewriter.INSTANCE.typed(raw);
        String summary = r.summary() == null ? null : join("：", r.summary().title(), r.summary().verdict());
        insert(c, "XIAOLIUREN", r.topic(), join(" · ", r.modeName(), r.topicName()),
                join(" · ", momentText(r.moment()), r.question()),
                summary, null, compact(req), raw);
    }

    /** 记录一次合盘：甲乙两方摘要、请求与结果快照。 */
    public void recordHepan(Caller c, Hepan.Request req, Hepan.Result r) {
        if (!owned(c) || r == null) return;
        List<String> titles = new ArrayList<>();
        if (r.sections() != null) for (Hepan.Section s : r.sections()) if (s.items() != null && !s.items().isEmpty()) titles.add(s.title());
        var input = new Hepan.Request(normalized(c, req.partyA()), normalized(c, req.partyB()));
        if (input.partyA() == null || input.partyB() == null) return;
        recordHepan(c, partyText(input.partyA(), r.partyA()), partyText(input.partyB(), r.partyB()),
                titles.isEmpty() ? "合盘对照" : "对照：" + String.join("、", titles), input, r);
    }

    /** 合盘历史的输入会被前端原样恢复，保留原结构，只替换为规范化后的内容。 */
    private Hepan.PartyInput normalized(Caller c, Hepan.PartyInput p) {
        var in = normalized(c, p.profileId(), p.birth(), p.options());
        if (in == null) return null;
        return new Hepan.PartyInput(p.profileId(), p.birth() == null ? null : in.birth(), p.options() == null ? null : in.options());
    }

    private static String partyText(Hepan.PartyInput in, Hepan.Party p) {
        Chart ch = p.chart();
        String who = in.birth() != null ? birthText(in.birth(), null)
                : join(" ", p.profileName(), ch.gender() == null ? null : "MALE".equals(ch.gender().name()) ? "男" : "女");
        return join(" · ", who, ch.pillarsText());
    }

    /** partyA / partyB 为甲乙两方的输入摘要。 */
    public void recordHepan(Caller c, String partyA, String partyB, String resultSummary, Object input, Object result) {
        if (!owned(c)) return;
        String a = cut(partyA, 250), b = cut(partyB, 250);
        Long id = insert(c, "HEPAN", null, join(" · ", join(" / ", a, b), "合盘"), join("；", a == null ? null : "甲方 " + a, b == null ? null : "乙方 " + b),
                resultSummary, null, input, result);
        try {
            if (id != null) db.update("update reading_history set party_a_summary = ?, party_b_summary = ? where id = ?", a, b, id);
        } catch (RuntimeException e) {
            log.warn("record hepan party summaries failed: {}", e.toString());
        }
    }

    // ---------- 查询 ----------

    public record HistoryItem(long id, String module, String moduleName, String topic, String title, String inputSummary,
                              String resultSummary, Long recordId, boolean hasNote, String partyASummary, String partyBSummary,
                              String createdAt) {}
    public record HistoryDetail(long id, String module, String moduleName, String topic, String title, String inputSummary,
                                String resultSummary, Long recordId, boolean recordAvailable, String partyASummary, String partyBSummary,
                                JsonNode input, JsonNode result,
                                String readingPass, String createdAt) {}

    private JsonNode parse(String s) {
        if (s == null) return null;
        try { return om.readTree(s); } catch (Exception e) { return null; }
    }

    @Transactional(readOnly = true)
    public PageResult<HistoryItem> list(Caller c, String module, Integer page, Integer size) {
        c.requireOwner();
        String m = module == null || module.isBlank() ? null : module.trim().toUpperCase(Locale.ROOT);
        if (m != null && !MODULES.contains(m)) throw ApiException.invalid("module", "板块无效");
        int p = page == null ? 1 : page, s = size == null ? 20 : size;
        if (p < 1) throw ApiException.invalid("page", "page 须从1开始");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        String w = ownerWhere(c) + (m == null ? "" : " and module = ?");
        List<Object> args = new ArrayList<>(List.of(ownerId(c)));
        if (m != null) args.add(m);
        long total = db.queryForObject("select count(*) from reading_history where " + w, Long.class, args.toArray());
        args.add(s);
        args.add((long) (p - 1) * s);
        com.foresight.output.ContentFilter filter = content.filter(c);
        List<HistoryItem> list = db.query("select h.*, (select count(*) from user_notes n where n.target_type = 'HISTORY' and n.target_id = h.id) as note_count "
                        + "from reading_history h where " + w.replace("user_id", "h.user_id").replace("guest_session_id", "h.guest_session_id").replace("module =", "h.module =")
                        + " order by h.id desc limit ? offset ?",
                (rs, i) -> {
                    String summary = rs.getString("result_summary");
                    // 摘要保存于测算当时，读取时按当前访问者的有效隐藏集合再过滤
                    if (filter.active() && summary != null) summary = visibleSummary(filter, summary, parse(rs.getString("result_json")));
                    return new HistoryItem(rs.getLong("id"), rs.getString("module"), MODULE_NAMES.get(rs.getString("module")),
                        rs.getString("topic"), rs.getString("title"), rs.getString("input_summary"), summary,
                        nullableLong(rs, "record_id"), rs.getInt("note_count") > 0, rs.getString("party_a_summary"), rs.getString("party_b_summary"), Times.format(rs.getTimestamp("created_at").toLocalDateTime()));
                },
                args.toArray());
        return new PageResult<>(list, p, s, total);
    }

    private static Long nullableLong(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    private Map<String, Object> owned(Caller c, long id) {
        c.requireOwner();
        List<Map<String, Object>> rows = db.queryForList("select * from reading_history where id = ?", id);
        if (rows.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "历史记录不存在");
        Map<String, Object> row = rows.get(0);
        Long u = row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue();
        Long g = row.get("guest_session_id") == null ? null : ((Number) row.get("guest_session_id")).longValue();
        c.checkOwner(u, g);
        return row;
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    /**
     * 重新打开：直接返回保存时的结果快照，不重新计算、不扣次数。
     * 八字类（八字、穷通、三命）另按现有机制补发 X-Reading-Pass，便于继续切换专题而不重复扣次；合盘补发双盘凭证。
     */
    @Transactional(readOnly = true)
    public HistoryDetail open(Caller c, long id, HttpServletRequest req, HttpServletResponse res) {
        Map<String, Object> row = owned(c, id);
        String module = str(row.get("module"));
        Long recordId = row.get("record_id") == null ? null : ((Number) row.get("record_id")).longValue();
        JsonNode result = parse(str(row.get("result_json")));
        com.foresight.output.ContentFilter filter = content.filter(c);
        String storedSummary = str(row.get("result_summary"));
        String resultSummary = storedSummary;
        if (filter.active() && result != null) {
            JsonNode before = result.deepCopy();
            filter.tree(result);
            if (storedSummary != null) resultSummary = visibleSummary(filter, storedSummary, before, result);
        } else if (filter.active() && storedSummary != null) {
            resultSummary = visibleSummary(filter, storedSummary, null);
        }
        boolean recordAvailable = false;
        String pass = null;
        if (recordId != null) {
            Integer n = db.queryForObject("select count(*) from fortune_records where id = ?", Integer.class, recordId);
            recordAvailable = n != null && n > 0;
        }
        // 合盘补发绑定甲乙两张盘的凭证，与单盘凭证不通用。
        if ("HEPAN".equals(module) && result != null) {
            try {
                JsonNode a = result.at("/partyA/chart"), b = result.at("/partyB/chart");
                if (a.isObject() && b.isObject()) {
                    gate.grantForHepan(c, req, res, om.treeToValue(a, Chart.class), om.treeToValue(b, Chart.class));
                    pass = res.getHeader(ReadingGate.PASS_HEADER);
                }
            } catch (Exception e) {
                log.debug("grant hepan pass failed: {}", e.toString());
            }
        }
        if (("BAZI".equals(module) || "QIONGTONG".equals(module) || "SANMING".equals(module)) && result != null) {
            try {
                JsonNode chartNode = result.get("chart");
                Chart chart = chartNode != null && !chartNode.isNull() ? om.treeToValue(chartNode, Chart.class)
                        : recordAvailable ? readings.get(c, recordId).chart() : null;
                if (chart != null) {
                    gate.grantFor(c, req, res, () -> chart);
                    pass = res.getHeader(ReadingGate.PASS_HEADER);
                }
            } catch (Exception e) {
                log.debug("grant reading pass failed: {}", e.toString());
            }
        }
        Object created = row.get("created_at");
        LocalDateTime t = created instanceof Timestamp ts ? ts.toLocalDateTime() : (LocalDateTime) created;
        // 快照写入时已按测算接口的规则改写，这里原样返回，避免二次改写
        JsonNode safeResult = result;
        return new HistoryDetail(id, module, MODULE_NAMES.get(module), str(row.get("topic")), str(row.get("title")),
                str(row.get("input_summary")), resultSummary, recordId, recordAvailable,
                str(row.get("party_a_summary")), str(row.get("party_b_summary")),
                parse(str(row.get("input_json"))), safeResult, pass, Times.format(t));
    }

    @Transactional
    private String visibleSummary(com.foresight.output.ContentFilter filter, String summary, JsonNode stored) {
        if (stored == null) return summary;
        JsonNode before = stored.deepCopy();
        JsonNode after = stored.deepCopy();
        filter.tree(after);
        return visibleSummary(filter, summary, before, after);
    }

    /**
     * 历史摘要取自保存时的结果。结果快照被再次过滤时，若摘要就是结果中的摘要文字（或其组合），换成过滤后的文字；
     * 若摘要文字已不在过滤后的结果中，说明它来自被隐藏的内容，改为占位文字。
     */
    private String visibleSummary(com.foresight.output.ContentFilter filter, String summary, JsonNode before, JsonNode after) {
        if (before == null || after == null || before.equals(after)) return summary;
        for (String ptr : new String[]{"/report/summary/text", "/summary/text", "/summary/plainText"}) {
            JsonNode b = before.at(ptr), a = after.at(ptr);
            if (b.isTextual() && summary.equals(b.asText())) return a.isTextual() ? a.asText() : com.foresight.output.ContentFilter.HIDDEN;
        }
        JsonNode bt = before.at("/summary/title"), bv = before.at("/summary/verdict");
        if (bt.isTextual() || bv.isTextual()) {
            String joined = join("：", bt.isTextual() ? bt.asText() : null, bv.isTextual() ? bv.asText() : null);
            if (summary.equals(joined)) {
                JsonNode at = after.at("/summary/title"), av = after.at("/summary/verdict");
                String now = join("：", at.isTextual() ? at.asText() : null, av.isTextual() ? av.asText() : null);
                return now == null ? com.foresight.output.ContentFilter.HIDDEN : now;
            }
        }
        if (!after.toString().contains(jsonText(summary))) return com.foresight.output.ContentFilter.HIDDEN;
        return summary;
    }

    private String jsonText(String s) {
        try { String q = om.writeValueAsString(s); return q.substring(1, q.length() - 1); }
        catch (Exception e) { return s; }
    }

    public void delete(Caller c, long id) {
        owned(c, id);
        db.update("delete from user_notes where target_type = 'HISTORY' and target_id = ?", id);
        db.update("update user_favorites set history_id = null where history_id = ?", id);
        db.update("delete from reading_history where id = ?", id);
    }

    /** 校验历史归属，供笔记使用。 */
    public void requireOwned(Caller c, long id) { owned(c, id); }
}
