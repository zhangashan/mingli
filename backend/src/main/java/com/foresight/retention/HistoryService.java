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
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 测算历史：记录六个板块每次测算的输入摘要与结果快照。
 * 登录用户与游客都会记录，匿名调用不记录；每人最多保留 {@link #MAX_PER_OWNER} 条，超出淘汰最旧。
 * 写入失败只记日志，不影响测算结果与扣次。
 */
@Service
public class HistoryService {
    private static final Logger log = LoggerFactory.getLogger(HistoryService.class);
    public static final int MAX_PER_OWNER = 500;
    /** HEPAN（合盘）在历史中单独归类，开关跟随 BAZI 板块。 */
    public static final List<String> MODULES = List.of("BAZI", "SANMING", "QIONGTONG", "MEIHUA", "LIUYAO", "XIAOLIUREN", "HEPAN");
    public static final Map<String, String> MODULE_NAMES = Map.of(
            "BAZI", "八字", "SANMING", "三命通会", "QIONGTONG", "穷通调候",
            "MEIHUA", "梅花易数", "LIUYAO", "六爻", "XIAOLIUREN", "小六壬", "HEPAN", "合盘");

    private final JdbcTemplate db;
    private final ObjectMapper om;
    private final ReadingService readings;
    private final ReadingGate gate;

    public HistoryService(JdbcTemplate db, ObjectMapper om, ReadingService readings, ReadingGate gate) {
        this.db = db; this.om = om; this.readings = readings; this.gate = gate;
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

    private Long insert(Caller c, String module, String topic, String title, String inputSummary, String resultSummary,
                        Long recordId, Object input, Object result) {
        if (!owned(c)) return null;
        try {
            GeneratedKeyHolder kh = new GeneratedKeyHolder();
            // 引文隐藏、来源改写等规则依赖 DTO 类型，必须在序列化前按测算接口同一套规则改写
            String in = write(input), out = write(OutputRewriter.INSTANCE.rewrite(result));
            db.update(con -> {
                PreparedStatement ps = con.prepareStatement("insert into reading_history (user_id, guest_session_id, module, topic, title, "
                        + "input_summary, result_summary, record_id, input_json, result_json, created_at) values (?,?,?,?,?,?,?,?,?,?,?)",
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
        Integer n = db.queryForObject("select count(*) from reading_history where " + w, Integer.class, id);
        if (n == null || n <= MAX_PER_OWNER) return;
        List<Long> old = db.queryForList("select id from reading_history where " + w + " order by id asc limit ?", Long.class, id, n - MAX_PER_OWNER);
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

    public void recordReading(Caller c, Requests.Reading req, Responses.ReadingResult r) {
        if (!owned(c) || r == null) return;
        Topic t = r.report().topic();
        String pillars = r.chart().pillarsText();
        String topicName = t.label + (r.report().targetYear() != null ? " " + r.report().targetYear() : "");
        insert(c, moduleOf(t), t.name(), join(" · ", pillars, topicName),
                join(" · ", birthText(req.birth(), req.profileId()), topicName),
                r.report().summary() == null ? null : r.report().summary().text(),
                r.recordId(), req, r);
    }

    public void recordBatch(Caller c, Requests.BatchReading req, Responses.BatchResult r) {
        if (!owned(c) || r == null) return;
        String pillars = r.chart().pillarsText();
        for (Responses.BatchItem item : r.results()) {
            Topic t = item.report().topic();
            String topicName = t.label + (item.report().targetYear() != null ? " " + item.report().targetYear() : "");
            var snapshot = new Responses.ReadingResult(item.recordId(), item.saved(), r.chart(), item.report(), Times.format(Times.now()));
            insert(c, moduleOf(t), t.name(), join(" · ", pillars, topicName),
                    join(" · ", birthText(req.birth(), req.profileId()), topicName),
                    item.report().summary() == null ? null : item.report().summary().text(),
                    item.recordId(), req, snapshot);
        }
    }

    public void recordSanming(Caller c, Requests.SanmingReading req, Sanming r) {
        if (!owned(c) || r == null) return;
        String pillars = null;
        try { pillars = readings.sanmingChart(c, req).pillarsText(); } catch (RuntimeException ignored) { }
        List<String> mods = new ArrayList<>();
        if (r.modules() != null) for (Sanming.Module m : r.modules()) mods.add(m.module());
        insert(c, "SANMING", null, join(" · ", pillars, "三命通会"),
                join(" · ", req.chartId() != null ? "记录 #" + req.chartId() : birthText(req.birth(), req.profileId()), String.join("/", mods)),
                null, req.chartId(), req, r);
    }

    public void recordMeihua(Caller c, Meihua.DivineRequest req, Meihua.DivineResult r) {
        if (!owned(c) || r == null) return;
        String ben = r.chart() == null || r.chart().benGua() == null ? null : r.chart().benGua().fullName();
        String bian = r.chart() == null || r.chart().bianGua() == null ? null : r.chart().bianGua().fullName();
        insert(c, "MEIHUA", r.topic() == null ? null : r.topic().name(), join(" · ", ben, r.topicTitle()),
                join(" · ", r.methodName(), r.castTime(), r.question()),
                join(" → ", ben, bian), null, req, r);
    }

    public void recordLiuyao(Caller c, Liuyao.DivineRequest req, Liuyao.DivineResult r) {
        if (!owned(c) || r == null) return;
        String ben = r.benGua() == null ? null : r.benGua().fullName();
        String bian = r.bianGua() == null ? null : r.bianGua().fullName();
        insert(c, "LIUYAO", r.topic(), join(" · ", ben, r.topicTitle()),
                join(" · ", r.methodName(), r.castTime(), r.question()),
                join(" → ", ben, bian), null, req, r);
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
                summary, null, req, raw);
    }

    /** 记录一次合盘：甲乙两方摘要、请求与结果快照。 */
    public void recordHepan(Caller c, Hepan.Request req, Hepan.Result r) {
        if (!owned(c) || r == null) return;
        List<String> titles = new ArrayList<>();
        if (r.sections() != null) for (Hepan.Section s : r.sections()) if (s.items() != null && !s.items().isEmpty()) titles.add(s.title());
        recordHepan(c, partyText(req.partyA(), r.partyA()), partyText(req.partyB(), r.partyB()),
                titles.isEmpty() ? "合盘对照" : "对照：" + String.join("、", titles), req, r);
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
        List<HistoryItem> list = db.query("select h.*, (select count(*) from user_notes n where n.target_type = 'HISTORY' and n.target_id = h.id) as note_count "
                        + "from reading_history h where " + w.replace("user_id", "h.user_id").replace("guest_session_id", "h.guest_session_id").replace("module =", "h.module =")
                        + " order by h.id desc limit ? offset ?",
                (rs, i) -> new HistoryItem(rs.getLong("id"), rs.getString("module"), MODULE_NAMES.get(rs.getString("module")),
                        rs.getString("topic"), rs.getString("title"), rs.getString("input_summary"), rs.getString("result_summary"),
                        nullableLong(rs, "record_id"), rs.getInt("note_count") > 0, rs.getString("party_a_summary"), rs.getString("party_b_summary"), Times.format(rs.getTimestamp("created_at").toLocalDateTime())),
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
                str(row.get("input_summary")), str(row.get("result_summary")), recordId, recordAvailable,
                str(row.get("party_a_summary")), str(row.get("party_b_summary")),
                parse(str(row.get("input_json"))), safeResult, pass, Times.format(t));
    }

    @Transactional
    public void delete(Caller c, long id) {
        owned(c, id);
        db.update("delete from user_notes where target_type = 'HISTORY' and target_id = ?", id);
        db.update("update user_favorites set history_id = null where history_id = ?", id);
        db.update("delete from reading_history where id = ?", id);
    }

    /** 校验历史归属，供笔记使用。 */
    public void requireOwned(Caller c, long id) { owned(c, id); }
}
