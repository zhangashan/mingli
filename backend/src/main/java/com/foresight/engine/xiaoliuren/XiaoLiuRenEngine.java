package com.foresight.engine.xiaoliuren;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import com.foresight.domain.Times;
import com.foresight.dto.XiaoLiuRen.*;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.Solar;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.foresight.engine.xiaoliuren.XlrRules.*;

@Service
public class XiaoLiuRenEngine {
    private final XlrRules rules;
    private final XlrTopics topics;
    private final XlrFate fate;
    private final Map<Integer, List<Conclusion>> extra = new HashMap<>();

    /** 仅在 Spring 容器中启用补录内容。 */
    @org.springframework.beans.factory.annotation.Autowired
    void enableSupplement() {
        for (JsonNode r : com.foresight.output.ContentCatalog.INSTANCE.file("xiaoliuren")) {
            String t = r.path("text").asText();
            extra.computeIfAbsent(r.path("anchor").asInt(), k -> new ArrayList<>())
                    .add(new Conclusion(r.path("title").asText(), t, t, r.path("polarity").asText(), List.of("补充旧说"), List.of(cite(r.get("citation")))));
        }
    }

    private List<Conclusion> withExtra(List<Conclusion> in) {
        if (extra.isEmpty() || in == null) return in;
        List<Conclusion> out = new ArrayList<>();
        Set<Integer> done = new HashSet<>();
        for (Conclusion c : in) {
            out.add(c);
            if (c.citations() != null) for (Cite k : c.citations())
                if (extra.containsKey(k.lineStart()) && done.add(k.lineStart())) out.addAll(extra.get(k.lineStart()));
        }
        return out;
    }

    public DivineResult divine(DivineRequest req) {
        DivineResult r = cast(req);
        if (extra.isEmpty()) return r;
        List<Cell> cells = r.cells().stream().map(c -> new Cell(c.palaceIndex(), c.palace(), c.element(), c.elementLabel(), c.yinYang(),
                c.fortune(), c.branch(), c.branchElement(), c.zodiac(), c.relative(), c.god(), c.star(), c.starElement(),
                c.starRelation(), c.starRelationText(), c.direction(), c.fineDirection(), c.dayPalace(), c.hourPalace(), c.self(),
                c.yongShen(), c.starRole(), c.branchRole(), c.palaceRole(), withExtra(c.readings()))).toList();
        List<Section> sections = r.sections().stream().map(s -> new Section(s.key(), s.title(), withExtra(s.conclusions()))).toList();
        return new DivineResult(r.mode(), r.modeName(), r.topic(), r.topicName(), r.gender(), r.question(), r.moment(), r.birth(),
                r.steps(), r.reverse(), r.dayPalace(), r.hourPalace(), r.selfPalace(), r.yongShenPalace(), cells, r.relations(),
                r.summary(), sections, r.methodCitations(), r.notes(), r.ruleVersion());
    }

    public XiaoLiuRenEngine(XlrRules rules) {
        this.rules = rules;
        this.topics = new XlrTopics(rules);
        this.fate = new XlrFate(rules);
    }

    static final Map<Mode, String> MODE_NAMES = new LinkedHashMap<>();
    static {
        MODE_NAMES.put(Mode.TIME, "时间起课");
        MODE_NAMES.put(Mode.NUMBER, "数字起课");
        MODE_NAMES.put(Mode.DRAW, "抽签起课");
        MODE_NAMES.put(Mode.CHAR, "汉字起课");
        MODE_NAMES.put(Mode.FATE, "占命三盘");
        MODE_NAMES.put(Mode.QUICK, "马前速断");
    }

    public Meta meta() {
        List<ModeInfo> modes = new ArrayList<>();
        MODE_NAMES.forEach((m, n) -> {
            JsonNode e = switch (m) {
                case FATE -> rules.at("/fate/method/NATAL");
                case QUICK -> rules.at("/quick/method");
                default -> rules.at("/methods/" + m.name());
            };
            modes.add(new ModeInfo(m.name(), n, e.get("plainText").asText(), conclusion(n, e)));
        });
        List<TopicInfo> ts = new ArrayList<>();
        for (JsonNode t : rules.topics()) {
            ts.add(new TopicInfo(t.get("id").asText(), t.get("name").asText(), t.get("section").asText(),
                    XlrTopics.yongLabel(t.get("yongShen").asText()), t.path("needsGender").asBoolean(false),
                    t.path("needsSubject").asBoolean(false), t.path("special").asText(null),
                    t.at("/intro/plainText").asText()));
        }
        List<PalaceInfo> ps = new ArrayList<>();
        for (int i = 0; i < 6; i++) ps.add(palaceInfo(i));
        List<BranchInfo> bs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            JsonNode b = rules.branch(i);
            bs.add(new BranchInfo(i + 1, b.get("name").asText(), b.get("zodiac").asText(), b.get("yinYang").asText(),
                    b.get("element").asText(), b.get("god").asText(), b.get("hours").asText()));
        }
        List<Conclusion> pr = new ArrayList<>();
        Map<String, String> titles = new LinkedHashMap<>();
        titles.put("branch", "排地支"); titles.put("relative", "定六亲"); titles.put("god", "装六神"); titles.put("star", "起五星");
        titles.put("judge", "看用神定吉凶"); titles.put("priority", "主次作用"); titles.put("godRole", "六神作用");
        titles.put("starRole", "五星作用"); titles.put("taiji", "转太极");
        titles.forEach((k, v) -> pr.add(conclusion(v, rules.at("/principles/" + k))));
        Map<String, String> scopes = new LinkedHashMap<>();
        scopes.put("NATAL", "本命盘"); scopes.put("DECADE", "大运盘"); scopes.put("YEAR", "流年盘");
        scopes.put("MONTH", "流月盘"); scopes.put("CHILD", "十岁前小运");
        return new Meta("小六壬马前课", rules.version(), strings(rules.at("/source/chapters")), modes, ts, ps, bs,
                RELATIVES, GODS, STARS, strings(rules.at("/quick/items")), cites(rules.at("/palaceCites")), pr, scopes,
                strings(rules.at("/source/notes")));
    }

    public Strokes strokes(String text) {
        if (text == null || text.isBlank() || text.length() > 12) throw ApiException.invalid("text", "请输入 1–12 个汉字");
        List<Integer> out = new ArrayList<>();
        for (char c : text.toCharArray()) out.add(rules.strokesOf(c));
        return new Strokes(text, out);
    }

    PalaceInfo palaceInfo(int i) {
        JsonNode p = rules.palace(i);
        String el = p.get("element").asText();
        List<Integer> nums = new ArrayList<>();
        p.get("numbers").forEach(n -> nums.add(n.asInt()));
        return new PalaceInfo(i, p.get("name").asText(), el, p.get("elementLabel").asText(), p.get("yinYang").asText(),
                p.get("fortune").asText(), p.get("direction").asText(), p.get("season").asText(), p.get("color").asText(),
                p.get("appearance").asText(), p.get("age").asText(), p.get("palm").asText(), p.get("palmCol").asInt(),
                p.get("palmRow").asInt(), nums, p.get("wealthNumber").asInt(), p.get("body").asText(),
                rules.at("/elements/" + el + "/organs").asText(), p.get("keywords").asText(),
                conclusion(p.get("name").asText() + "宫所主", p.get("meaning")),
                conclusion(p.get("name").asText() + "宫性格", p.get("character")));
    }

    static List<String> strings(JsonNode n) {
        List<String> out = new ArrayList<>();
        n.forEach(x -> out.add(x.asText()));
        return out;
    }

    static List<Cite> cites(JsonNode n) {
        List<Cite> out = new ArrayList<>();
        n.forEach(x -> out.add(cite(x)));
        return out;
    }

    // ---------------------------------------------------------------- moments

    static final class M {
        LocalDate solar; Integer lunarYear; int month; int day; boolean leap; String lunarText;
        int branch; LocalTime time;
        MomentInfo info() {
            return new MomentInfo(solar == null ? null : solar.toString(), lunarYear, month, day, leap, lunarText,
                    branch + 1, BRANCHES.get(branch) + "时", time == null ? null : Times.hhmm(time));
        }
    }

    static M moment(Moment in, String field, boolean required) {
        LocalDateTime now = Times.now();
        M m = new M();
        if (in == null) {
            if (required) throw ApiException.invalid(field, "请填写日期");
            in = new Moment(CalendarType.SOLAR, now.toLocalDate().toString(), null, null, null, false, Times.hhmm(now.toLocalTime()), null);
        }
        CalendarType type = in.calendarType() != null ? in.calendarType() : (in.lunarDay() != null ? CalendarType.LUNAR : CalendarType.SOLAR);
        if (type == CalendarType.LUNAR) {
            if (in.lunarMonth() == null || in.lunarMonth() < 1 || in.lunarMonth() > 12) throw ApiException.invalid(field + ".lunarMonth", "农历月份应为 1–12");
            if (in.lunarDay() == null || in.lunarDay() < 1 || in.lunarDay() > 30) throw ApiException.invalid(field + ".lunarDay", "农历日应为 1–30");
            m.month = in.lunarMonth();
            m.day = in.lunarDay();
            m.leap = Boolean.TRUE.equals(in.lunarLeapMonth());
            if (in.lunarYear() != null) {
                m.lunarYear = in.lunarYear();
                m.solar = CalendarEngine.lunarToSolar(in.lunarYear(), m.month, m.day, m.leap);
                m.lunarText = CalendarEngine.lunarText(m.solar);
            } else {
                m.lunarText = "农历" + (m.leap ? "闰" : "") + m.month + "月" + m.day + "日";
            }
        } else if (type == CalendarType.SOLAR) {
            LocalDate d;
            try {
                d = in.solarDate() == null || in.solarDate().isBlank() ? now.toLocalDate() : LocalDate.parse(in.solarDate());
            } catch (DateTimeParseException e) {
                throw new ApiException(ErrorCode.INVALID_DATE, "公历日期格式应为 yyyy-MM-dd");
            }
            if (d.getYear() < CalendarEngine.MIN_YEAR || d.getYear() > CalendarEngine.MAX_YEAR)
                throw new ApiException(ErrorCode.INVALID_DATE, "年份超出支持范围（1900–2100）");
            Lunar l = Solar.fromYmd(d.getYear(), d.getMonthValue(), d.getDayOfMonth()).getLunar();
            m.solar = d;
            m.lunarYear = l.getYear();
            m.month = Math.abs(l.getMonth());
            m.leap = l.getMonth() < 0;
            m.day = l.getDay();
            m.lunarText = CalendarEngine.lunarText(d);
        } else {
            throw ApiException.invalid(field + ".calendarType", "历法只支持公历或农历");
        }
        if (in.time() != null && !in.time().isBlank()) {
            try { m.time = LocalTime.parse(in.time()); }
            catch (DateTimeParseException e) { throw ApiException.invalid(field + ".time", "时间格式应为 HH:mm"); }
        }
        if (in.hourBranch() != null) {
            m.branch = branchIndex(in.hourBranch(), field + ".hourBranch");
            if (m.time != null && CalendarEngine.hourBranch(m.time.getHour()) != m.branch) m.time = null;
        } else {
            if (m.time == null) m.time = now.toLocalTime().withSecond(0).withNano(0);
            m.branch = CalendarEngine.hourBranch(m.time.getHour());
        }
        return m;
    }

    static int branchIndex(Integer v, String field) {
        if (v == null || v < 1 || v > 12) throw ApiException.invalid(field, "地支应为 1–12（子至亥）");
        return v - 1;
    }

    static int range(Integer v, int lo, int hi, String field, String label) {
        if (v == null || v < lo || v > hi) throw ApiException.invalid(field, label + "应为 " + lo + "–" + hi);
        return v;
    }

    /** Reduce an arbitrarily long digit string to 1..6. */
    static int digits(String s, String field) {
        if (s == null || !s.matches("\\d{1,40}")) throw ApiException.invalid(field, "请输入 1–40 位正整数");
        BigInteger n = new BigInteger(s);
        if (n.signum() == 0) throw ApiException.invalid(field, "数字需大于 0");
        int r = n.mod(BigInteger.valueOf(6)).intValue();
        return r == 0 ? 6 : r;
    }

    static final class Path {
        final List<Step> steps = new ArrayList<>();
        int at;
        final boolean reverse;
        Path(int start, boolean reverse) { this.at = start; this.reverse = reverse; }
        int add(String label, String input, int n) {
            at = reverse ? XlrChart.countBack(at, n) : XlrChart.count(at, n);
            steps.add(new Step(steps.size() + 1, label, input, n, at, PALACES.get(at)));
            return at;
        }
        int jump(String label, String input, int palace) {
            at = palace;
            steps.add(new Step(steps.size() + 1, label, input, 0, at, PALACES.get(at)));
            return at;
        }
    }

    static String hourInput(int b) { return BRANCHES.get(b) + "时"; }

    // ---------------------------------------------------------------- divine

    private DivineResult cast(DivineRequest req) {
        if (req == null || req.mode() == null) throw ApiException.invalid("mode", "请选择起课方式");
        if (req.question() != null && req.question().length() > 100) throw ApiException.invalid("question", "所问之事不超过 100 字");
        if (req.mode() == Mode.FATE) return fate(req);
        if (req.mode() == Mode.QUICK) return quick(req);

        String topicId = req.topic() == null || req.topic().isBlank() ? "GENERAL" : req.topic();
        JsonNode topic = rules.topic(topicId);
        if (topic == null) throw ApiException.invalid("topic", "该小六壬占问事项暂不支持");
        if (topic.path("needsGender").asBoolean(false) && req.gender() == null)
            throw ApiException.invalid("gender", "「" + topic.get("name").asText() + "」需要选择性别");
        String special = topic.path("special").asText(null);
        if ("NAME".equals(special)) return name(req, topic);
        if ("CODE".equals(special)) return code(req, topic);
        if ("AUSPICIOUS".equals(special)) return auspicious(req, topic);
        if ("PREGNANCY".equals(special)) return pregnancy(req, topic);

        M m = moment(req.moment(), "moment", false);
        Path path = new Path(0, false);
        List<String> notes = new ArrayList<>();
        int day;
        int hb = m.branch;
        switch (req.mode()) {
            case TIME -> day = path.add("日宫", "农历" + m.day + "日", m.day);
            case DRAW -> {
                day = path.add("日宫", "农历" + m.day + "日", m.day);
                hb = branchIndex(req.drawBranch(), "drawBranch");
            }
            case CHAR -> {
                int s;
                String ch = req.character() == null ? "" : req.character().trim();
                if (req.strokes() != null) s = range(req.strokes(), 1, 64, "strokes", "笔画数");
                else {
                    if (ch.length() != 1) throw ApiException.invalid("character", "请输入一个汉字");
                    s = rules.strokesOf(ch.charAt(0));
                    if (s == 0) throw ApiException.invalid("character", "无法识别该字的笔画，请手动填写笔画数");
                    notes.add("笔画数按 Unicode 字库自动统计，如与所用写法不同可手动修改。");
                }
                day = path.add("字宫", (ch.isEmpty() ? "" : "「" + ch + "」") + s + "画", s);
            }
            case NUMBER -> {
                int n = digits(req.number(), "number");
                day = path.add("数宫", req.number() + (req.number().equals(String.valueOf(n)) ? "" : "（取" + n + "）"), n);
            }
            default -> throw ApiException.invalid("mode", "不支持的起课方式");
        }
        int hour = path.add(req.mode() == Mode.DRAW ? "签宫" : "时宫", req.mode() == Mode.DRAW ? BRANCHES.get(hb) + "签" : hourInput(hb), hb + 1);
        XlrChart c = new XlrChart(rules, day, hour, hb, day);
        if (req.taiji() != null && !req.taiji().isBlank() && !"自身".equals(req.taiji())) {
            if (!RELATIVES.contains(req.taiji())) throw ApiException.invalid("taiji", "太极点应为六亲之一");
            c.setSelf(rules, c.palaceOfRelative(req.taiji()));
            notes.add("已转太极：以原盘" + req.taiji() + "（" + c.branchName(c.self) + "）为自身重新定六亲。");
        }
        String subject = req.subject() == null || req.subject().isBlank() ? "父母" : req.subject();
        if (!RELATIVES.contains(subject)) throw ApiException.invalid("subject", "所问对象应为六亲之一");
        if (topic.path("needsSubject").asBoolean(false) && "自身".equals(subject) && topicId.equals("GENDER"))
            throw ApiException.invalid("subject", "性别断法请选择自身以外的六亲");

        XlrTopics.Outcome o = topics.judge(topic, c, req.gender(), subject, req.mode() == Mode.DRAW ? null : m.time);
        List<Section> sections = new ArrayList<>(o.sections());
        sections.add(common(c, o.yongShen()));
        sections.add(waigua(c));
        List<Cite> mc = new ArrayList<>();
        mc.add(cite(rules.at("/methods/" + req.mode().name() + "/citation")));
        for (String k : List.of("branch", "relative", "god", "star", "judge")) mc.add(cite(rules.at("/principles/" + k + "/citation")));
        if (c.self != c.hour) mc.add(cite(rules.at("/principles/taiji/citation")));
        return new DivineResult(req.mode().name(), MODE_NAMES.get(req.mode()), topicId, topic.get("name").asText(),
                gender(req), req.question(), m.info(), null, path.steps, false, day, hour, c.self, o.yongShen(),
                cells(c, o.yongShen(), null), relations(c), o.summary(), sections, mc, notes, rules.version());
    }

    static String gender(DivineRequest r) { return r.gender() == null ? null : r.gender().name(); }

    List<Cell> cells(XlrChart c, Integer yong, XlrFate.Roles roles) {
        List<Cell> out = new ArrayList<>();
        for (int p = 0; p < 6; p++) {
            JsonNode pi = rules.palace(p);
            JsonNode bi = rules.branch(c.branch[p]);
            String rel = c.starRelation(p);
            List<Conclusion> rd = new ArrayList<>();
            String r = c.relative[p], g = c.godName(p), pn = PALACES.get(p);
            rd.add(conclusion(r + "临" + pn, rules.relative(r).get("onPalace").get(pn)));
            rd.add(conclusion(g + "临" + r, rules.god(g).get("onRelative").get(r)));
            rd.add(conclusion(g + "临" + pn, rules.god(g).get("onPalace").get(pn)));
            rd.add(topics.starConclusion(c, p));
            out.add(new Cell(p, pn, pi.get("element").asText(), pi.get("elementLabel").asText(), pi.get("yinYang").asText(),
                    pi.get("fortune").asText(), c.branchName(p), bi.get("element").asText(), bi.get("zodiac").asText(),
                    r, g, c.starName(p), c.star[p] == 5 ? null : XlrChart.ELEMENTS.get(c.star[p]),
                    rel, XlrTopics.starText(c, p), c.direction(p), c.fineDirection(p),
                    p == c.day, p == c.hour, p == c.self, yong != null && yong == p,
                    roles == null ? null : roles.star[p], roles == null ? null : roles.branch[p], roles == null ? null : roles.palace[p], rd));
        }
        return out;
    }

    List<Relation> relations(XlrChart c) {
        List<Relation> out = new ArrayList<>();
        int d = XlrChart.PALACE_EL[c.day], h = XlrChart.PALACE_EL[c.hour];
        String rel = XlrChart.relation(d, h);
        out.add(new Relation(PALACES.get(c.day) + "（" + XlrChart.ELEMENTS.get(d) + "）", PALACES.get(c.hour) + "（" + XlrChart.ELEMENTS.get(h) + "）",
                rel, "日宫对时宫：" + XlrTopics.REL_TEXT.get(rel)));
        int b = c.branchEl(c.self), pe = XlrChart.PALACE_EL[c.self];
        String r2 = XlrChart.relation(pe, b);
        out.add(new Relation(PALACES.get(c.self) + "（" + XlrChart.ELEMENTS.get(pe) + "）", "自身" + c.branchName(c.self) + "（" + XlrChart.ELEMENTS.get(b) + "）",
                r2, "宫位对自身地支：" + XlrTopics.REL_TEXT.get(r2)));
        return out;
    }

    Section common(XlrChart c, int yong) {
        List<Conclusion> list = new ArrayList<>();
        list.add(topics.palaceMeaning(yong));
        if (yong != c.self) {
            int s = c.self;
            list.add(conclusion("自身临" + PALACES.get(s), rules.relative("自身").get("onPalace").get(PALACES.get(s)), "自身"));
            list.add(conclusion(c.godName(s) + "临自身", rules.god(c.godName(s)).get("onRelative").get("自身"), "自身"));
            list.add(topics.starConclusion(c, s));
        }
        return new Section("common", "用神宫义与自身", list);
    }

    Section waigua(XlrChart c) {
        String h = PALACES.get(c.hour), d = PALACES.get(c.day);
        List<Conclusion> list = new ArrayList<>();
        JsonNode head = rules.at("/waigua/head");
        String what = List.of("婚姻", "钱财", "疾病", "口舌灾祸", "刑事诉讼", "病重之人").get(c.hour);
        list.add(derived("外卦 · 时占" + h, head, "外卦参考：时辰落" + h + "，传统上推测来人所问多与" + what + "有关。", "NEUTRAL", "仅供参考"));
        JsonNode e = rules.at("/waigua/table/" + h + "/" + d);
        if (!e.isMissingNode()) list.add(conclusion("时占" + h + " · 日占" + d, e, "仅供参考"));
        return new Section("waigua", "马前外卦（参考）", list);
    }

    // ---------------------------------------------------------------- special modes

    DivineResult pregnancy(DivineRequest req, JsonNode topic) {
        M b = moment(req.birth(), "birth", true);
        int age = range(req.age(), 1, 120, "age", "年龄");
        int pm = range(req.pregnancyMonth(), 1, 12, "pregnancyMonth", "怀孕月份");
        Path path = new Path(0, false);
        path.add("生月", "农历" + b.month + "月", b.month);
        path.add("生日", "农历" + b.day + "日", b.day);
        int ageP = path.add("年龄", age + "岁", age);
        int self = path.add("孕月", pm + "月", pm);
        XlrChart c = new XlrChart(rules, ageP, self, XlrChart.monthBranch(pm), ageP);
        XlrTopics.Outcome o = topics.judge(topic, c, Gender.FEMALE, "子孙", null);
        return new DivineResult(req.mode().name(), MODE_NAMES.get(req.mode()), "PREGNANCY", topic.get("name").asText(), "FEMALE",
                req.question(), null, b.info(), path.steps, false, ageP, self, self, o.yongShen(), cells(c, o.yongShen(), null),
                relations(c), o.summary(), o.sections(), List.of(cite(topic.at("/intro/citation"))),
                List.of("怀胎男女断法原文未载五星起法，盘面五星比照日宫从年龄落宫起，仅供参考。"), rules.version());
    }

    DivineResult auspicious(DivineRequest req, JsonNode topic) {
        M m = moment(req.moment(), "moment", false);
        Path path = new Path(0, false);
        int mp = path.add("月宫", "农历" + m.month + "月", m.month);
        int dp = path.add("日宫", "农历" + m.day + "日", m.day);
        int hp = path.add("时宫", hourInput(m.branch), m.branch + 1);
        XlrChart c = new XlrChart(rules, dp, hp, m.branch, dp);
        List<Conclusion> list = new ArrayList<>();
        List<Fact> facts = new ArrayList<>();
        JsonNode dayE = topic.get("onPalace").get(PALACES.get(dp));
        JsonNode hourE = topic.get("onHour").get(PALACES.get(hp));
        list.add(conclusion(PALACES.get(dp) + "日所宜", dayE, "择日"));
        facts.add(new Fact("此日所宜", dayE.get("plainText").asText()));
        boolean clash = XlrChart.offset(mp, dp) == 3;
        list.add(derived("月日是否相冲", topic.get("clash"), clash
                ? "月宫" + PALACES.get(mp) + "与日宫" + PALACES.get(dp) + "相对相冲，此日不吉。"
                : "月宫" + PALACES.get(mp) + "与日宫" + PALACES.get(dp) + "不相冲。", clash ? "NEGATIVE" : "POSITIVE", "择日"));
        facts.add(new Fact("月日相冲", clash ? "相冲" : "不相冲"));
        M b = null;
        if (req.birth() != null) {
            b = moment(req.birth(), "birth", true);
            int bp = XlrChart.count(XlrChart.count(0, b.month), b.day);
            boolean bc = XlrChart.offset(bp, dp) == 3;
            String r = XlrChart.relation(XlrChart.PALACE_EL[dp], XlrChart.PALACE_EL[bp]);
            boolean bad = bc || r.equals("克") || r.equals("耗");
            list.add(derived("与本人生日对照", topic.get("clash"), "本人生日落" + PALACES.get(bp) + "，所选日落" + PALACES.get(dp) + "，"
                    + (bc ? "两宫相冲，不宜选用。" : bad ? "两宫五行相克，不宜选用。" : "两宫不冲不克，可以选用。"), bad ? "NEGATIVE" : "POSITIVE", "择日"));
            facts.add(new Fact("本人生日宫", PALACES.get(bp) + (bad ? "（冲克）" : "（无冲克）")));
            clash |= bad;
        }
        list.add(conclusion(PALACES.get(hp) + "时辰所宜", hourE, "择时"));
        facts.add(new Fact("此时所宜", hourE.get("plainText").asText()));
        String hr = XlrChart.relation(XlrChart.PALACE_EL[dp], XlrChart.PALACE_EL[hp]);
        boolean gen = hr.equals("生") || hr.equals("泄");
        boolean ctl = hr.equals("克") || hr.equals("耗");
        list.add(derived("日时生克", topic.get("hour"), "日宫" + PALACES.get(dp) + "与时宫" + PALACES.get(hp)
                + (gen ? "五行相生，是较好的时辰。" : ctl ? "五行相克，不宜选这个时辰。" : "五行相同，不算相克。"),
                gen ? "POSITIVE" : ctl ? "NEGATIVE" : "NEUTRAL", "择时"));
        List<String> good = new ArrayList<>();
        for (int k = 0; k < 12; k++) {
            int p = XlrChart.count(dp, k + 1);
            String r = XlrChart.relation(XlrChart.PALACE_EL[dp], XlrChart.PALACE_EL[p]);
            if (r.equals("生") || r.equals("泄")) good.add(BRANCHES.get(k) + "时（" + PALACES.get(p) + "）");
        }
        facts.add(new Fact("当日相生时辰", String.join("、", good)));
        Summary s = new Summary("择吉 · " + PALACES.get(dp) + "日", clash ? "NEGATIVE" : "POSITIVE", clash ? "此日有冲克" : "此日无冲克",
                dayE.get("text").asText(), dayE.get("plainText").asText(), "日宫", PALACES.get(dp), facts);
        return new DivineResult(req.mode().name(), MODE_NAMES.get(req.mode()), "AUSPICIOUS", "择吉", gender(req), req.question(),
                m.info(), b == null ? null : b.info(), path.steps, false, dp, hp, hp, dp, cells(c, dp, null), relations(c), s,
                List.of(new Section("topic", "择吉断法", list)), List.of(cite(topic.at("/intro/citation"))), List.of(), rules.version());
    }

    DivineResult name(DivineRequest req, JsonNode topic) {
        String n = req.name() == null ? "" : req.name().trim();
        List<Integer> st = req.nameStrokes();
        if (n.isEmpty() || n.length() > 8) throw ApiException.invalid("name", "请输入 1–8 个字的姓名");
        if (st == null || st.isEmpty()) {
            st = new ArrayList<>();
            for (char ch : n.toCharArray()) {
                int s = rules.strokesOf(ch);
                if (s == 0) throw ApiException.invalid("name", "无法识别「" + ch + "」的笔画，请手动填写");
                st.add(s);
            }
        }
        if (st.size() != n.length()) throw ApiException.invalid("nameStrokes", "笔画数个数需与姓名字数一致");
        Path path = new Path(0, false);
        for (int i = 0; i < n.length(); i++) {
            int s = range(st.get(i), 1, 64, "nameStrokes", "笔画数");
            path.add("第" + (i + 1) + "字", "「" + n.charAt(i) + "」" + s + "画", s);
        }
        return single(req, topic, path, "姓名「" + n + "」", List.of(conclusion("姓名起法", topic.get("rule"))));
    }

    DivineResult code(DivineRequest req, JsonNode topic) {
        int r = digits(req.code(), "code");
        Path path = new Path(0, false);
        path.add("号码", req.code() + "（余" + (r == 6 ? 0 : r) + "）", r);
        return single(req, topic, path, "号码「" + req.code() + "」", List.of(conclusion("号码起法", topic.get("intro"))));
    }

    DivineResult single(DivineRequest req, JsonNode topic, Path path, String label, List<Conclusion> head) {
        int p = path.at;
        JsonNode pi = rules.palace(p);
        List<Conclusion> list = new ArrayList<>();
        list.add(topics.palaceMeaning(p));
        list.add(conclusion(PALACES.get(p) + "宫性格", pi.get("character")));
        list.addAll(head);
        boolean good = XlrChart.isGood(p);
        JsonNode mean = pi.get("meaning");
        Summary s = new Summary(label + "落" + PALACES.get(p), good ? "POSITIVE" : "NEGATIVE", good ? "吉宫" : "凶宫",
                mean.get("text").asText(), mean.get("plainText").asText(), "落宫", PALACES.get(p),
                List.of(new Fact("落宫", PALACES.get(p)), new Fact("五行", pi.get("elementLabel").asText()), new Fact("意象", pi.get("keywords").asText())));
        return new DivineResult(req.mode().name(), MODE_NAMES.get(req.mode()), topic.get("id").asText(), topic.get("name").asText(),
                gender(req), req.question(), null, null, path.steps, false, p, p, p, p, List.of(), List.of(), s,
                List.of(new Section("topic", topic.get("name").asText() + "断法", list)), List.of(cite(topic.at("/intro/citation"))),
                List.of(), rules.version());
    }

    DivineResult quick(DivineRequest req) {
        if (req.gender() == null) throw ApiException.invalid("gender", "马前速断需要选择性别");
        M b = moment(req.birth(), "birth", true);
        M m = moment(req.moment(), "moment", false);
        boolean female = req.gender() == Gender.FEMALE;
        Path path = new Path(female ? 4 : 0, female);
        path.add("生月", "农历" + b.month + "月", b.month);
        path.add("生日", "农历" + b.day + "日", b.day);
        path.add("占月", "农历" + m.month + "月", m.month);
        int dp = path.add("占日", "农历" + m.day + "日", m.day);
        int hp = path.add("占时", hourInput(m.branch), m.branch + 1);
        String pn = PALACES.get(hp);
        JsonNode q = rules.at("/quick/palaces/" + pn);
        String item = req.topic() == null || req.topic().isBlank() || "GENERAL".equals(req.topic()) ? null : req.topic();
        if (item != null && !q.get("items").has(item)) throw ApiException.invalid("topic", "马前速断不支持该事项");
        List<Conclusion> list = new ArrayList<>();
        list.add(conclusion("事占" + pn, q.get("general")));
        if (item != null) list.add(conclusion(pn + " · 问" + item, q.get("items").get(item), "所问"));
        List<Conclusion> others = new ArrayList<>();
        for (String it : strings(rules.at("/quick/items"))) if (!it.equals(item)) others.add(conclusion(pn + " · 问" + it, q.get("items").get(it)));
        JsonNode main = item == null ? q.get("general") : q.get("items").get(item);
        boolean good = XlrChart.isGood(hp);
        Summary s = new Summary("马前速断 · " + pn, good ? "POSITIVE" : "NEGATIVE", good ? "吉宫" : "凶宫",
                main.get("text").asText(), main.get("plainText").asText(), "时辰落宫", pn,
                List.of(new Fact("起法", female ? "女从小吉逆起" : "男从大安顺起"), new Fact("落宫", pn)));
        return new DivineResult("QUICK", MODE_NAMES.get(Mode.QUICK), item == null ? "GENERAL" : item, item == null ? "综合" : item,
                gender(req), req.question(), m.info(), b.info(), path.steps, female, dp, hp, hp, hp, List.of(), List.of(), s,
                List.of(new Section("topic", "马前占卜", list), new Section("others", "其余事项", others)),
                List.of(cite(rules.at("/quick/method/citation")), cite(rules.at("/quick/note"))),
                List.of("原书注明：以上民间马前简易速断法不是祖传秘籍，只供参考。"), rules.version());
    }

    DivineResult fate(DivineRequest req) {
        if (req.gender() == null) throw ApiException.invalid("gender", "占命需要选择性别");
        M b = moment(req.birth(), "birth", true);
        FateScope scope = req.fateScope() == null ? FateScope.NATAL : req.fateScope();
        Path path = new Path(0, false);
        path.add("生月", "农历" + b.month + "月", b.month);
        int dp = path.add("生日", "农历" + b.day + "日", b.day);
        int hp = path.add("生时", hourInput(b.branch), b.branch + 1);
        List<String> notes = new ArrayList<>();
        XlrChart c;
        String label;
        switch (scope) {
            case NATAL -> { c = new XlrChart(rules, dp, hp, b.branch, dp); label = "本命盘"; }
            case DECADE -> {
                int age = range(req.age(), 0, 119, "age", "年龄");
                int k = age / 10;
                int p = path.jump("大运", (k * 10) + "岁运", (hp + k) % 6);
                c = new XlrChart(rules, hp, hp, b.branch, hp);
                c.setSelf(rules, p);
                label = (k * 10) + "岁大运盘";
            }
            case YEAR, MONTH -> {
                int age = range(req.age(), 10, 119, "age", "流年年龄");
                int yb = yearBranch(req, b, age);
                int dec = path.jump("大运", (age / 10 * 10) + "岁运", (hp + age / 10) % 6);
                int yp = path.jump("流年", age + "岁" + BRANCHES.get(yb) + "年", (dec + age % 10) % 6);
                if (scope == FateScope.YEAR) {
                    c = new XlrChart(rules, dec, yp, yb, dec);
                    label = age + "岁流年盘";
                } else {
                    int fm = range(req.flowMonth(), 1, 12, "flowMonth", "流月");
                    int fp = path.jump("流月", "农历" + fm + "月", (yp + fm) % 6);
                    c = new XlrChart(rules, yp, fp, XlrChart.monthBranch(fm), yp);
                    label = age + "岁" + fm + "月流月盘";
                }
            }
            case CHILD -> {
                int age = range(req.age(), 1, 10, "age", "小运年龄");
                int yb = yearBranch(req, b, age);
                int p = path.jump("小运", age + "岁" + BRANCHES.get(yb) + "年", (hp + age - 1) % 6);
                c = new XlrChart(rules, hp, p, yb, hp);
                notes.add("小运原文未载五星起法，比照流年从大运宫（生时落宫）起木星。");
                label = age + "岁小运盘";
            }
            default -> throw ApiException.invalid("fateScope", "不支持的命盘类型");
        }
        XlrFate.Roles roles = fate.roles(c, req.gender());
        XlrTopics.Outcome o = fate.judge(c, roles, label, topics);
        List<Cite> mc = new ArrayList<>(List.of(cite(rules.at("/fate/method/plates/citation")), cite(rules.at("/fate/method/" + scope.name() + "/citation"))));
        notes.add("按书中命例，空亡宫不安地盘人事。");
        return new DivineResult("FATE", MODE_NAMES.get(Mode.FATE), scope.name(), label, gender(req), req.question(), null, b.info(),
                path.steps, false, c.day, c.hour, c.self, c.self, cells(c, c.self, roles), relations(c), o.summary(), o.sections(),
                mc, notes, rules.version());
    }

    static int yearBranch(DivineRequest req, M b, int age) {
        if (req.yearBranch() != null) return branchIndex(req.yearBranch(), "yearBranch");
        if (b.lunarYear == null) throw ApiException.invalid("yearBranch", "请填写出生年份或指定流年地支");
        return XlrChart.yearBranch(b.lunarYear + age);
    }
}
