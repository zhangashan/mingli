package com.foresight.engine.meihua;

import com.foresight.domain.Times;
import com.foresight.dto.Meihua;
import com.foresight.dto.Meihua.*;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.CalendarEngine;
import com.foresight.engine.meihua.MeihuaCaster.Board;
import com.foresight.engine.meihua.MeihuaCaster.Cast;
import com.foresight.engine.meihua.MeihuaRuleSet.*;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.Solar;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.foresight.engine.meihua.MeihuaInputs.clean;
import static com.foresight.engine.meihua.MeihuaRuleSet.ZHI;

/** 梅花易数起卦与解读引擎。无状态，只按规则库原文输出。 */
@Component
public class MeihuaEngine {
    static final Map<Method, String> METHOD_NAMES = Map.of(Method.TIME, "时间起卦", Method.NUMBER, "数字起卦",
            Method.TEXT, "文字起卦", Method.DIRECTION, "方位起卦", Method.MANUAL, "手动起卦");
    static final Map<String, String> FIVE_STATES = Map.of("WANG", "旺", "XIANG", "相", "XIU", "休", "QIU", "囚", "SI", "死");
    static final Map<String, String> STRENGTH = Map.of("WANG", "旺", "SHUAI", "衰", "PING", "平");
    static final List<String> TONES = List.of("PING", "SHANG", "QU", "RU");
    static final String TONE_NAMES = "平上去入";
    /** 约定：应期远近按专题性质取一档，仅用于筛选应期取法。 */
    static final Map<Meihua.Topic, String> HORIZON = Map.of(
            Meihua.Topic.JIA_ZHAI, "FAR", Meihua.Topic.WU_SHE, "FAR",
            Meihua.Topic.QIU_MING, "NEAR", Meihua.Topic.QIU_MOU, "NEAR", Meihua.Topic.GUAN_SONG, "NEAR",
            Meihua.Topic.XING_REN, "VERY_NEAR", Meihua.Topic.SHI_WU, "IMMEDIATE", Meihua.Topic.YIN_SHI, "IMMEDIATE", Meihua.Topic.YE_JIAN, "IMMEDIATE");
    /** 约定：古占中多属「问吉事」的专题。 */
    static final Set<Meihua.Topic> AUSPICIOUS = EnumSet.of(Meihua.Topic.QIU_MOU, Meihua.Topic.QIU_MING,
            Meihua.Topic.QIU_CAI, Meihua.Topic.JIAO_YI);

    private final MeihuaRuleSet set;
    private final XlrRules strokes;
    final MeihuaCaster caster;
    private List<MeihuaRule> extra = List.of();

    @Autowired
    public MeihuaEngine(@Value("${foresight.meihua.location:" + MeihuaLoader.DEFAULT_LOCATION + "}") String location, XlrRules strokes) {
        this(new MeihuaLoader(location).load(), strokes);
    }

    /** 仅在 Spring 容器中启用补录内容。 */
    @Autowired
    void enableSupplement() {
        Set<String> paths = new HashSet<>(MeihuaFeatures.PATHS);
        paths.add("ben.lineBalance");
        List<MeihuaRule> xs = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode r : com.foresight.output.ContentCatalog.INSTANCE.file("meihua")) {
            String id = r.path("id").asText(), topic = r.path("topic").asText();
            try {
                if (!topic.equals("*") && set.topicInfo.values().stream().noneMatch(t -> topic.equals(t.ruleCode())))
                    throw new IllegalArgumentException("专题未知 " + topic);
                Conclusion v = new Conclusion(id, r.path("title").asText(), r.path("level").asText(), r.path("text").asText(),
                        r.path("plainText").asText(), com.foresight.output.ContentCatalog.citations(r), com.foresight.output.ContentCatalog.SECTION);
                xs.add(new MeihuaRule(id, topic, 0, MeihuaCondition.parse(r.get("when"), paths), v));
            } catch (IllegalArgumentException e) {
                throw new com.foresight.exception.RuleLoadException(id + ": " + e.getMessage());
            }
        }
        extra = List.copyOf(xs);
    }

    public MeihuaEngine(MeihuaRuleSet set, XlrRules strokes) {
        this.set = set;
        this.strokes = strokes;
        this.caster = new MeihuaCaster(set);
    }

    public MeihuaRuleSet ruleSet() { return set; }

    public Version version() {
        return new Version(set.version(), set.version(), set.ruleCount(), set.ruleCount(), set.trigramCount(),
                set.hexagramCount(), set.citationCount(), set.modules(), Times.format(set.loadedAt()));
    }

    public List<TopicInfo> topics() { return List.copyOf(set.topicInfo.values()); }

    public List<TrigramInfo> trigrams() { return set.guas.stream().map(Gua::info).toList(); }

    public DivineResult divine(DivineRequest req) { return divine(req, Times.now()); }

    DivineResult divine(DivineRequest req, LocalDateTime now) {
        if (req.method() == null) throw ApiException.invalid("method", "请选择起卦方式");
        Meihua.Topic topic = req.topic() == null ? Meihua.Topic.GENERAL : Meihua.Topic.parse(req.topic());
        if (topic == null) throw ApiException.invalid("topic", "不支持的占问专题");
        String question = req.question();
        if (question != null && question.length() > 100) throw ApiException.invalid("question", "所问事项不能超过100个字");
        Integer mb = MeihuaInputs.branch(req.monthBranch(), "monthBranch");
        String posture = MeihuaInputs.posture(req.waiyingState());
        String extDir = MeihuaInputs.externalDirection(req.waiyingDirection());
        String color = MeihuaInputs.color(req.waiyingColor());

        List<String> notes = new ArrayList<>();
        Moment mo = moment(req, now.truncatedTo(ChronoUnit.SECONDS), notes);
        Cast cast = null;
        Board b;
        Casting casting;
        if (req.method() == Method.MANUAL) {
            b = caster.board(need(MeihuaInputs.trigram(req.upperTrigram(), "upperTrigram"), "upperTrigram", "请选择上卦"),
                    need(MeihuaInputs.trigram(req.lowerTrigram(), "lowerTrigram"), "lowerTrigram", "请选择下卦"),
                    range(req.movingLine(), 6, "movingLine", "动爻"));
            casting = new Casting(null, "手动起卦", null, null, null, null, null);
        } else {
            cast = switch (req.method()) {
                case TIME -> {
                    int sum = mo.yearNum + mo.month + mo.day;
                    notes.add("年月日时起卦：年支数 " + mo.yearNum + " + 月数 " + mo.month + " + 日数 " + mo.day + " = " + sum
                            + "，除八取上卦；加时支数 " + mo.hourNum + " = " + (sum + mo.hourNum) + "，除八取下卦、除六取动爻。");
                    yield caster.cast("cm_time_ymdh", Map.of("yearNum", mo.yearNum, "monthNum", mo.month, "dayNum", mo.day, "hourNum", mo.hourNum));
                }
                case NUMBER -> byNumber(req, mo, notes);
                case TEXT -> byText(req, notes);
                default -> caster.cast("cm_houtian_duanfa", Map.of(
                        "objectTrigram", set.gua(need(MeihuaInputs.trigram(req.objectTrigram(), "objectTrigram"), "objectTrigram", "请选择所见物象之卦")).code(),
                        "direction", need(MeihuaInputs.direction(req.direction()), "direction", "请选择方位"),
"hourNum", mo.hourNum));
            };
            b = cast.board();
            if (req.method() == Method.DIRECTION)
                notes.add("后天端法：物象" + b.upper().view().name() + "为上卦，方位" + b.lower().view().name() + "为下卦；两卦数加时支数 "
                        + mo.hourNum + " = " + cast.movingSum() + "，除六取动爻。");
            CastMethod m = cast.method();
            casting = new Casting(m.id(), m.title(), m.tradition(), m.basis(), cast.upperSum(), cast.lowerSum(), cast.movingSum());
        }

        String zhi = mb == null ? mo.monthZhi : ZHI.get(mb - 1);
        TopicInfo info = set.topicInfo.get(topic);
        Map<String, Object> f = MeihuaFeatures.of(set, b, zhi);
        context(f, b, mo, cast, topic, posture, extDir, color);
        long yang = (b.upper().binary() + b.lower().binary()).chars().filter(ch -> ch == '1').count();
        f.put("ben.lineBalance", yang > 3 ? "YANG" : yang < 3 ? "YIN" : "EVEN");
        if (info.ignoreTiYong()) f.keySet().removeIf(p -> !MeihuaFeatures.neutral(p));

        return new DivineResult(set.version(), req.method(), METHOD_NAMES.get(req.method()), topic, info.title(), clean(question),
                Times.format(mo.time), mo.info(), chart(b, zhi, info.ignoreTiYong()), sections(f, info),
                new Insights(insight("TI", "体卦", b.ti(), info), insight("YONG", "用卦", b.yong(), info)),
                casting, notes, set.disclaimer);
    }

    private static <T> T need(T v, String field, String msg) {
        if (v == null) throw ApiException.invalid(field, msg);
        return v;
    }

    private static int range(Integer v, int max, String field, String label) {
        if (v == null || v < 1 || v > max) throw ApiException.invalid(field, label + "应为 1–" + max);
        return v;
    }

    // ------------------------------------------------------------------ casting inputs

    private Cast byNumber(DivineRequest req, Moment mo, List<String> notes) {
        Long[] ns = {req.num1(), req.num2(), req.num3()};
        for (int i = 0; i < 3; i++)
            if (ns[i] != null && (ns[i] < 1 || ns[i] > 999_999_999L)) throw ApiException.invalid("num" + (i + 1), "数字应为 1–999999999 的正整数");
        long n1 = need(req.num1(), "num1", "请至少填写一个数字");
        if (req.num3() != null) {
            long n2 = need(req.num2(), "num2", "填写第三个数时需同时填写第二个数");
            notes.add("三数分定上卦、下卦、动爻为今人通行约定，原典未载此法。");
            return caster.cast("cm_number_three", Map.of("n1", n1, "n2", n2, "n3", req.num3()));
        }
        if (req.num2() != null) {
            notes.add("两数起卦类推原典「邻夜扣门借物占」，动爻加计时辰数。");
            return caster.cast("cm_number_two", Map.of("n1", n1, "n2", req.num2(), "hourNum", mo.hourNum));
        }
        notes.add("一数起卦类推原典「物数占例」，下卦取时辰数，动爻为两数之和。");
        return caster.cast("cm_number_one", Map.of("n1", n1, "hourNum", mo.hourNum));
    }

    private Cast byText(DivineRequest req, List<String> notes) {
        String raw = req.text();
        if (raw == null || raw.isBlank() || raw.length() > 20) throw ApiException.invalid("text", "起卦文字应为 1–20 个字");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FFF) sb.append(c);
            else if (!ignorable(c)) throw ApiException.invalid("text", "文字起卦仅支持常用汉字");
        }
        String t = sb.toString();
        int n = t.length();
        if (n == 0) throw ApiException.invalid("text", "请输入汉字");
        if (n == 1) {
            long l, r;
            if (req.leftStrokes() != null || req.rightStrokes() != null) {
                l = range(req.leftStrokes(), 64, "leftStrokes", "左侧笔画");
                r = range(req.rightStrokes(), 64, "rightStrokes", "右侧笔画");
            } else {
                int total = strokes.strokesOf(t.charAt(0));
                if (total < 2) throw ApiException.invalid("text", "「" + t + "」只有一画，无法分左右起卦");
                l = Math.max(1, Math.min(total - 1, set.leftStrokesOf(t.charAt(0))));
                r = total - l;
                notes.add("一字占须分左右笔画；此处按部首位置或对半分画自动估算，仅作参考。");
            }
            notes.add("「" + t + "」左 " + l + " 画、右 " + r + " 画。");
            return caster.cast("cm_char_single", Map.of("script", "REGULAR", "leftStrokes", l, "rightStrokes", r));
        }
        if (n <= 3) {
            List<Integer> v = new ArrayList<>();
            if (req.strokes() != null && !req.strokes().isEmpty()) {
                if (req.strokes().size() != n) throw ApiException.invalid("strokes", "笔画数量须与字数一致");
                for (Integer x : req.strokes()) v.add(range(x, 64, "strokes", "笔画"));
            } else for (char c : t.toCharArray()) v.add(strokes.strokesOf(c));
            StringJoiner j = new StringJoiner("、");
            for (int i = 0; i < n; i++) j.add(t.charAt(i) + " " + v.get(i) + " 画");
            notes.add("二字、三字以笔画起卦：" + j + "。");
            return caster.cast("cm_char_strokes", Map.of("strokes", v));
        }
        if (n <= 10) {
            List<String> v = new ArrayList<>();
            boolean given = req.tones() != null && !req.tones().isEmpty();
            if (given) {
                if (req.tones().size() != n) throw ApiException.invalid("tones", "声调数量须与字数一致");
                for (String x : req.tones()) {
                    if (x == null || !TONES.contains(x)) throw ApiException.invalid("tones", "声调应为 PING/SHANG/QU/RU");
                    v.add(x);
                }
            } else {
                for (char c : t.toCharArray()) {
                    int k = set.toneOf(c);
                    if (k == 0) throw ApiException.invalid("text", "未能确定「" + c + "」的声调，请换用其他汉字");
                    v.add(TONES.get(k - 1));
                }
            }
            StringJoiner j = new StringJoiner(" ");
            for (int i = 0; i < n; i++) j.add("" + t.charAt(i) + "（" + TONE_NAMES.charAt(TONES.indexOf(v.get(i))) + "）");
            notes.add("四至十字以平上去入四声起卦：" + j + "。"
                    + (given ? "" : "声调据《广韵》并参浊上变去自动判定，多音字只取一读。"));
            return caster.cast("cm_char_tones", Map.of("tones", v));
        }
        notes.add("十一字以上以字数起卦：共 " + n + " 字，上卦 " + n / 2 + " 字、下卦 " + (n - n / 2) + " 字。");
        return caster.cast("cm_char_count", Map.of("charCount", n));
    }

    static boolean ignorable(char c) {
        if (Character.isWhitespace(c) || Character.isSpaceChar(c)) return true;
        return switch (Character.getType(c)) {
            case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
                 Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION -> true;
            default -> false;
        };
    }

    // ------------------------------------------------------------------ calendar

    static final class Moment {
        LocalDateTime time;
        Integer lunarYear;
        int yearNum, month, day, hourNum;
        boolean leap, exact;
        String lunarText, monthZhi, dayZhi;
        String yearGz, monthGz, dayGz, hourGz;

        LunarInfo info() {
            String h = ZHI.get(hourNum - 1);
            return new LunarInfo(exact ? Times.format(time) : null, lunarYear, month, day, leap, lunarText,
                    yearGz, monthGz, dayGz, hourGz, yearNum, month, day, hourNum, ZHI.get(yearNum - 1), h, h + "时", monthZhi);
        }
    }

    private static LocalDateTime parseTime(String v) {
        String s = v.replace(' ', 'T');
        LocalDateTime t;
        try {
            try {
                t = LocalDateTime.parse(s, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (DateTimeParseException e) {
                t = OffsetDateTime.parse(s, DateTimeFormatter.ISO_OFFSET_DATE_TIME).withOffsetSameInstant(Times.BEIJING).toLocalDateTime();
            }
        } catch (DateTimeException e) {
            throw new ApiException(ErrorCode.INVALID_DATE, "起卦时间格式应为 yyyy-MM-ddTHH:mm");
        }
        if (t.getYear() < CalendarEngine.MIN_YEAR || t.getYear() > CalendarEngine.MAX_YEAR)
            throw new ApiException(ErrorCode.INVALID_DATE, "年份超出支持范围（1900–2100）");
        return t.truncatedTo(ChronoUnit.SECONDS);
    }

    /** 供测字复用同一历法口径。 */
    static Moment momentAt(String datetime, LocalDateTime now, List<String> notes) {
        Moment m = new Moment();
        String dt = clean(datetime);
        LocalDateTime t = dt == null ? now.truncatedTo(ChronoUnit.SECONDS) : parseTime(dt);
        LocalDate d = t.getHour() == 23 ? t.toLocalDate().plusDays(1) : t.toLocalDate();
        if (t.getHour() == 23) notes.add("23 时后属次日子时，日辰按次日计。");
        fill(m, d, t);
        return m;
    }

    private static Moment moment(DivineRequest req, LocalDateTime now, List<String> notes) {
        Moment m = new Moment();
        String dt = clean(req.datetime());
        Integer hour = MeihuaInputs.branch(req.lunarHour(), "lunarHour");
        Integer yb = MeihuaInputs.branch(req.yearBranch(), "yearBranch");
        boolean lunarDate = req.lunarYear() != null || req.lunarMonth() != null || req.lunarDay() != null || yb != null;
        if (lunarDate) {
            if (dt != null) throw ApiException.invalid("datetime", "公历时间与农历日期只能填写一种");
            m.month = range(req.lunarMonth(), 12, "lunarMonth", "农历月份");
            m.day = range(req.lunarDay(), 30, "lunarDay", "农历日");
            m.hourNum = need(hour, "lunarHour", "请填写时辰");
            m.leap = Boolean.TRUE.equals(req.lunarLeapMonth());
            LocalTime clock = LocalTime.of((m.hourNum - 1) * 2, 0);
            Integer y = req.lunarYear();
            if (y != null && y >= 1 && y <= 12) {
                if (yb != null && !yb.equals(y)) throw ApiException.invalid("yearBranch", "年支不一致");
                yb = y;
                y = null;
            }
            if (y != null) {
                LocalDate d = CalendarEngine.lunarToSolar(y, m.month, m.day, m.leap);
                fill(m, d, d.atTime(clock));
                if (yb != null && yb != m.yearNum) throw ApiException.invalid("yearBranch", "年支与农历年份不符");
            } else {
                m.yearNum = need(yb, "lunarYear", "请填写农历年份");
                // 只给年支时没有确切日期：月支按农历月推定（正月建寅），日辰缺省。
                m.time = now;
                m.monthZhi = ZHI.get((m.month + 1) % 12);
                m.lunarText = "农历" + ZHI.get(m.yearNum - 1) + "年" + (m.leap ? "闰" : "") + m.month + "月" + m.day + "日";
                if (clean(req.monthBranch()) == null) notes.add("未给出具体年份，月令按农历月份推定为" + m.monthZhi + "月。");
            }
            return m;
        }
        LocalDateTime t = dt == null ? now : parseTime(dt);
        // 约定：子时自 23 时起换日；年界为农历正月初一；闰月同本月；月支按节气。
        LocalDate d = t.getHour() == 23 ? t.toLocalDate().plusDays(1) : t.toLocalDate();
        if (t.getHour() == 23) notes.add("23 时后属次日子时，农历日按次日计。");
        fill(m, d, t);
        if (hour != null) {
            m.hourNum = hour;
            m.hourGz = BaziTables.ganZhi(CalendarEngine.hourIndex(CalendarEngine.dayIndex(d) % 10, hour - 1));
        }
        return m;
    }

    private static void fill(Moment m, LocalDate d, LocalDateTime t) {
        Lunar l = Solar.fromYmd(d.getYear(), d.getMonthValue(), d.getDayOfMonth()).getLunar();
        m.exact = true;
        m.time = t;
        m.lunarYear = l.getYear();
        m.yearGz = l.getYearInGanZhi();
        m.yearNum = ZHI.indexOf(l.getYearZhi()) + 1;
        m.month = Math.abs(l.getMonth());
        m.leap = l.getMonth() < 0;
        m.day = l.getDay();
        m.lunarText = CalendarEngine.lunarText(d);
        m.hourNum = CalendarEngine.hourBranch(t.getHour()) + 1;
        int mi = CalendarEngine.monthIndex(t), di = CalendarEngine.dayIndex(d);
        m.monthGz = BaziTables.ganZhi(mi);
        m.monthZhi = ZHI.get(mi % 12);
        m.dayGz = BaziTables.ganZhi(di);
        m.dayZhi = ZHI.get(di % 12);
        m.hourGz = BaziTables.ganZhi(CalendarEngine.hourIndex(di % 10, m.hourNum - 1));
    }

    // ------------------------------------------------------------------ reading

    private void context(Map<String, Object> f, Board b, Moment mo, Cast cast, Meihua.Topic topic,
                         String posture, String extDir, String color) {
        Gua ti = b.ti();
        if (cast != null) {
            f.put("casting.system", cast.method().tradition());
            if (cast.method().id().equals("cm_houtian_duanfa")) f.put("casting.method", "HOUTIAN_DUANFA");
        }
        Set<String> qTopics = new HashSet<>();
        if (topic.ruleCode != null) qTopics.add(topic.ruleCode);
        if (topic == Meihua.Topic.JIA_ZHAI || topic == Meihua.Topic.WU_SHE) qTopics.add("HOUSE");
        f.put("question.topic", new MeihuaCondition.AnyOf(qTopics));
        if (AUSPICIOUS.contains(topic)) f.put("question.tone", "AUSPICIOUS");
        String horizon = HORIZON.get(topic);
        if (horizon != null) {
            f.put("timing.horizon", horizon);
            if (horizon.equals("FAR") || horizon.equals("NEAR")) f.put("timing.useShengKeMonth", true);
        }
        if (mo.dayZhi != null) f.put("context.day.relation", set.relation(ti.element(), set.zhiElement.get(mo.dayZhi)));
        if (posture != null) {
            f.put("querent.posture", posture);
            f.put("context.posture", MeihuaInputs.CORE_POSTURE.get(posture));
        }
        boolean present = extDir != null || color != null;
        f.put("waiying.present", present);
        f.put("reading.needReason", true);
        if (!present) return;
        f.put("context.hasExternal", true);
        Set<String> types = new HashSet<>();
        if (extDir != null) {
            String code = set.lookups.get("directionToTrigram").get(extDir);
            if (code != null) {
                types.add("FANG");
                if ("SITTING".equals(posture)) types.add("ZUODUAN");
                f.put("context.direction.relation", set.relation(ti, set.byCode.get(code)));
            } else {
                f.put("waiying.direction", extDir);
                f.put("context.external.facing", extDir.equals("APPROACHING") ? "TOWARD" : "AWAY");
            }
        }
        if (color != null) {
            types.add("COLOR");
            String rel = set.relation(ti.element(), MeihuaInputs.COLOR_ELEMENT.get(color));
            f.put("context.external.relation", rel);
            f.put("context.external.tendency", MeihuaFeatures.tendency(rel));
            f.put("context.external.intensity", "FORM");
        }
        f.put("waiying.type", new MeihuaCondition.AnyOf(types));
        f.put("waiying.channel", "EYE");
    }

    private static List<Conclusion> match(List<MeihuaRule> rules, Map<String, Object> f, String category) {
        List<Conclusion> out = new ArrayList<>();
        for (MeihuaRule r : rules) if ((category == null || category.equals(r.category())) && r.when().test(f)) out.add(r.view());
        return out;
    }

    Sections sections(Map<String, Object> f, TopicInfo info) {
        List<Conclusion> ty = new ArrayList<>();
        if (!info.ignoreTiYong()) {
            ty.addAll(match(set.tiYong, f, null));
            ty.addAll(match(set.practice, f, "tiyong_advanced"));
        }
        List<Conclusion> topics = match(set.byTopic.getOrDefault(info.code(), List.of()), f, null);
        if (!info.ignoreTiYong()) ty.addAll(match(extra, f, "*"));
        if (info.ruleCode() != null) topics.addAll(match(extra, f, info.ruleCode()));
        return new Sections(ty, topics, match(set.practice, f, "yingqi"), match(set.practice, f, "waiying_keying"));
    }

    private Relation rel(Gua ti, Gua o) { return set.relations.get(set.relation(ti, o)); }

    private Chart chart(Board b, String zhi, boolean ignore) {
        Term t = set.terms.get(zhi);
        String five = t.fiveStates().get(b.ti().element());
        String ts = t.strength().get(b.ti().code()), ys = t.strength().get(b.yong().code());
        MonthSeason ms = new MonthSeason(zhi, t.element(), five, FIVE_STATES.get(five), set.elementNames.get(t.element()),
                zhi, t.term(), t.name(), t.element(), ts, STRENGTH.get(ts), ys, STRENGTH.get(ys));
        List<String> notes = new ArrayList<>();
        if (b.huFromBian()) notes.add("纯乾、纯坤「乾坤无互，互其变卦」，互卦取自变卦。");
        if (ignore) notes.add("原典「凡占天时，不分体用」，本专题不论体用生克。");
        return new Chart(b.movingLine(), b.tiPosition(), b.yongPosition(), b.ti().view(), b.yong().view(), rel(b.ti(), b.yong()), ms,
                set.hexagram(b.upper(), b.lower()), set.hexagram(b.huUpper(), b.huLower()), set.hexagram(b.bianUpper(), b.bianLower()),
                rel(b.ti(), b.huTi()), rel(b.ti(), b.huYong()), rel(b.ti(), b.bianGua()), b.huFromBian(), ignore, notes);
    }

    private static Insight insight(String role, String roleName, Gua g, TopicInfo info) {
        TrigramInfo i = g.info();
        String who = info.roles() == null ? null : info.roles().get(role.toLowerCase(Locale.ROOT));
        Map<String, List<String>> cats = new LinkedHashMap<>();
        i.categories().forEach((k, v) -> cats.put(k, v.subList(0, Math.min(6, v.size()))));
        return new Insight(role, who == null ? roleName : roleName + "（" + who + "）", i.number(), i.code(), i.name(), i.symbol(),
                i.element(), i.elementName(), i.houtianDirection(), i.season(), i.nature(), i.familyRole(), g.view(), cats,
                i.text(), i.plainText(), i.citations().stream().filter(c -> MeihuaLoader.CANON.equals(c.source())).limit(3).toList());
    }
}
