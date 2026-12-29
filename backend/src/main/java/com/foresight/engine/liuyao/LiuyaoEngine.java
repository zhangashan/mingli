package com.foresight.engine.liuyao;

import com.foresight.domain.Times;
import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.Board.*;
import com.foresight.engine.liuyao.LiuyaoRuleSet.*;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.nlf.calendar.Lunar;
import com.nlf.calendar.Solar;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.foresight.engine.liuyao.Gz.*;

/** 六爻起卦、装卦与解读引擎。无状态，只按规则库原文输出。 */
@Component
public class LiuyaoEngine {
    static final Map<Method, String> METHOD_NAMES = Map.of(Method.COIN, "摇钱起卦", Method.AUTO, "自动摇卦",
            Method.TIME, "时间起卦", Method.NUMBER, "数字起卦", Method.MANUAL, "手动起卦");
    static final Map<Integer, String> TARGET_CODES = Map.of(0, "XIONGDI", 1, "ZISUN", 2, "QICAI", 3, "GUANGUI", 4, "FUMU", -1, "SHI", -2, "YING");
    private static final Map<String, Integer> TARGETS = new HashMap<>();
    static {
        String[] rows = {"0 兄弟 XIONGDI XIONG_DI SIBLING BROTHER", "1 子孙 ZISUN ZI_SUN CHILDREN OFFSPRING", "2 妻财 QICAI QI_CAI WEALTH WIFE",
                "3 官鬼 GUANGUI GUAN_GUI OFFICIAL", "4 父母 FUMU FU_MU PARENT PARENTS", "-1 世爻 世 SHI SHIYAO SHI_YAO SELF", "-2 应爻 应 YING YINGYAO YING_YAO"};
        for (String row : rows) { String[] a = row.split(" "); for (int i = 1; i < a.length; i++) TARGETS.put(a[i], Integer.parseInt(a[0])); }
    }
    /** 各分区条数上限；指向具体角色的条目优先。 */
    static final int LIMIT = 24;
    private static final SecureRandom RND = new SecureRandom();

    private final LiuyaoRuleSet set;
    private Supplement extra;

    @Autowired
    public LiuyaoEngine(@Value("${foresight.liuyao.location:" + LiuyaoLoader.DEFAULT_LOCATION + "}") String location) {
        this(new LiuyaoLoader(location).load());
    }

    /** 仅在 Spring 容器中启用补录内容。 */
    @Autowired
    void enableSupplement() {
        extra = new Supplement(set);
    }
    public LiuyaoEngine(LiuyaoRuleSet set) { this.set = set; }
    public LiuyaoRuleSet ruleSet() { return set; }

    public Version version() {
        int n = set.rules.size(), ev = (int) set.rules.stream().filter(r -> r.when() != null).count(),
                dv = (int) set.rules.stream().filter(r -> r.side() != Side.SHARED).count();
        return new Version(set.version(), set.version(), n, n, set.ordered.size(), 8, set.topics.size(), set.documents,
                set.documents, set.quotes, set.ruleQuotes, ev, n - ev, dv, Collections.unmodifiableMap(set.modules),
                Collections.unmodifiableMap(set.xiangCounts), Times.format(set.loadedAt), stats(), set.mapping);
    }

    private Map<String, ModuleStat> stats() {
        Map<String, ModuleStat> o = new LinkedHashMap<>();
        for (var e : set.modules.entrySet()) {
            int ev = (int) set.rules.stream().filter(r -> r.module().equals(e.getKey()) && r.when() != null).count();
            o.put(e.getKey(), new ModuleStat(e.getValue(), ev, e.getValue() - ev));
        }
        return o;
    }
    public List<TopicInfo> topics() { return List.copyOf(set.publicTopics.values()); }
    public Reference reference() { return set.publicReference; }

    static String targetName(int t) { return t == Analysis.SHI ? "世爻" : t == Analysis.YING ? "应爻" : LIUQIN.get(t); }
    private static String clean(String v) { return v == null || v.isBlank() ? null : v.strip(); }

    /** 取 defaultYongshen 开头所指；婚姻无性别时按「关系未明时兼看世应」取应爻；择吉随事而定，未指定时取世爻。 */
    static int defaultTarget(String topic, String def, String gender) {
        if (topic.equals("marriage")) return "M".equals(gender) ? 2 : "F".equals(gender) ? 3 : Analysis.YING;
        for (String k : List.of("兄弟", "子孙", "妻财", "官鬼", "父母", "世爻", "应爻")) if (def.startsWith(k)) return TARGETS.get(k);
        if (topic.equals("auspicious_date")) return Analysis.SHI;
        throw new IllegalStateException(topic + " 无法确定默认用神: " + def);
    }

    public DivineResult divine(DivineRequest req) { return divine(req, Times.now()); }

    DivineResult divine(DivineRequest req, LocalDateTime now) {
        if (req.method() == null) throw ApiException.invalid("method", "请选择起卦方式");
        String topic = req.topic() == null ? "general" : req.topic().toLowerCase(Locale.ROOT);
        TopicInfo info = set.publicTopics.get(topic);
        if (info == null) throw ApiException.invalid("topic", "不支持的占问专题");
        if (req.question() != null && req.question().length() > 100) throw ApiException.invalid("question", "所问事项不能超过100个字");
        String question = clean(req.question());
        String gender = switch (req.gender() == null ? "" : req.gender()) {
            case "" -> null;
            case "MALE", "M", "男" -> "M";
            case "FEMALE", "F", "女" -> "F";
            default -> throw ApiException.invalid("gender", "性别应为 MALE 或 FEMALE");
        };
        School school = req.school() == null ? School.STANDARD : req.school();
        boolean zhu = school == School.ZHU_CHENBIN;
        int def = defaultTarget(topic, info.defaultYongshenText(), gender), target = def;
        String ov = clean(req.yongshenOverride());
        if (ov != null) {
            Integer t = TARGETS.get(ov.toUpperCase(Locale.ROOT));
            if (t == null) throw ApiException.invalid("yongshenOverride", "用神应为父母、兄弟、子孙、妻财、官鬼、世爻或应爻");
            target = t;
        }
        List<String> notes = new ArrayList<>();
        String dt = clean(req.datetime());
        LocalDateTime time = dt == null ? now.truncatedTo(ChronoUnit.SECONDS) : parseTime(dt);
        Lunar lu = Solar.fromYmdHms(time.getYear(), time.getMonthValue(), time.getDayOfMonth(), time.getHour(), time.getMinute(), time.getSecond()).getLunar();
        // 年月以节气交接时刻为界，日辰自 23 时子时起换日。
        String ygz = lu.getYearInGanZhiExact(), mgz = lu.getMonthInGanZhiExact(), dgz = lu.getDayInGanZhiExact(), hgz = lu.getTimeInGanZhi();
        LocalDate civil = time.getHour() == 23 ? time.toLocalDate().plusDays(1) : time.toLocalDate();
        Lunar day = Solar.fromYmd(civil.getYear(), civil.getMonthValue(), civil.getDayOfMonth()).getLunar();
        if (time.getHour() == 23) notes.add("23 时后属次日子时，日辰按次日计。");

        int[] v = cast(req, day, ZHI.indexOf(hgz.charAt(1)) + 1, notes);
        Board b = board(v, mgz.substring(1), dgz);
        var prev = lu.getPrevJie(false);
        int mod = time.getHour() * 60 + time.getMinute();
        boolean edge = Math.abs(mod - 23 * 60) <= 15 || Duration.between(ldt(prev.getSolar()), time).toMinutes() <= 30
                || Duration.between(time, ldt(lu.getNextJie(false).getSolar())).toMinutes() <= 30;
        int yb = ZHI.indexOf(ygz.charAt(1));
        String sub = clean(req.subscene()), dom = clean(req.dominantValue()), hz = clean(req.horizon());
        if (sub != null && !set.subscenes.known(sub)) throw ApiException.invalid("subscene", "不支持的细分场景");
        if (dom != null && !List.of("年", "月", "日", "时").contains(dom)) throw ApiException.invalid("dominantValue", "主事四值应为年、月、日或时");
        if (hz != null && !List.of("一日内", "数日", "一日至一月", "一月至一年", "一年以上", "近期", "远期").contains(hz))
            throw ApiException.invalid("horizon", "不支持的时间跨度");
        Subscenes.Resolved ss = set.subscenes.resolve(sub, topic, question, ov != null && target != Analysis.SHI);
        var ask = new Analysis.Ask(ZHI.indexOf(hgz.charAt(1)), ss.values(), dom, req.isMajorMatter(), hz);
        Analysis main = new Analysis(b, new Analysis.Ctx(topic, target, ov != null, zhu, gender, question, yb, edge, ask));
        Analysis alt = new Analysis(b, new Analysis.Ctx(topic, target, ov != null, !zhu, gender, question, yb, edge, ask));

        Ganzhi gz = new Ganzhi(ygz, mgz, dgz, hgz, ygz, mgz, dgz, hgz, zhi(b.m), dgz, List.of(zhi(b.k1), zhi(b.k2)),
                zhi(yb), zhi(b.m), gan(b.dg), zhi(b.d), hgz.substring(1), wx(elem(b.m)), wx(elem(b.d)),
                "甲" + zhi(xunOffset(b.dg, b.d)) + "旬", zhi(b.k1) + zhi(b.k2), prev.getName(),
                day.getYearInGanZhi() + "年" + day.getMonthInChinese() + "月" + day.getDayInChinese() + hgz.substring(1) + "时");
        GuaShen gs = new GuaShen("月卦身", zhi(b.guaShen), wx(elem(b.guaShen)), List.copyOf(b.guaShenPos), b.guaShenStatus(),
                !b.guaShenPos.isEmpty(), b.shi().yy == 1 ? "阳世" : "阴世");
        Patterns pt = new Patterns(List.copyOf(b.moves), b.where(x -> x.kong), b.where(x -> x.po), b.where(x -> x.andong), b.where(x -> x.ripo),
                b.actions, b.tombs, b.sanhe.stream().map(Group::view).toList(), b.yin, b.transition);
        if (ov == null && topic.equals("marriage") && gender == null) notes.add("未指明求测性别，按「关系未明时兼看世应」暂以应爻为用神，可改取妻财或官鬼。");
        if (ov == null && topic.equals("auspicious_date")) notes.add("择吉用神随所择之事而定，未指定时暂以世爻为用神。");
        return new DivineResult(set.version(), req.method(), METHOD_NAMES.get(req.method()), info.code(), info.title(), question,
                Times.format(time), school, zhu ? LiuyaoRuleSet.ZHU_SCHOOL_NAME : "通行口径", gz, Arrays.stream(v).boxed().toList(),
                view(b, false), b.c == null ? null : view(b, true), gs, yongshen(main, info, def), sections(main, alt), pt, Anonymizer.INSTANCE.text(notes), LiuyaoRuleSet.DISCLAIMER, new AskContext(ss.values(), ss.source(), dom, req.isMajorMatter(), hz));
    }

    Board board(int[] v, String month, String day) {
        return new Board(set, v, ZHI.indexOf(month.charAt(0)), GAN.indexOf(day.charAt(0)), ZHI.indexOf(day.charAt(1)));
    }

    private static LocalDateTime ldt(Solar s) { return LocalDateTime.of(s.getYear(), s.getMonth(), s.getDay(), s.getHour(), s.getMinute(), s.getSecond()); }

    private static LocalDateTime parseTime(String v) {
        String s = v.replace(' ', 'T');
        LocalDateTime t;
        try {
            try { t = LocalDateTime.parse(s, DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
            catch (DateTimeParseException e) { t = OffsetDateTime.parse(s, DateTimeFormatter.ISO_OFFSET_DATE_TIME).withOffsetSameInstant(Times.BEIJING).toLocalDateTime(); }
        } catch (DateTimeException e) {
            throw new ApiException(ErrorCode.INVALID_DATE, "起卦时间格式应为 yyyy-MM-ddTHH:mm");
        }
        if (t.getYear() < 1900 || t.getYear() > 2100) throw new ApiException(ErrorCode.INVALID_DATE, "年份超出支持范围（1900–2100）");
        return t.truncatedTo(ChronoUnit.SECONDS);
    }

    // ------------------------------------------------------------ casting

    private static int[] coinsOf(Gua g, Collection<Integer> moving) {
        int[] v = new int[6];
        for (int p = 1; p <= 6; p++) v[p - 1] = moving.contains(p) ? (g.bit(p) == 1 ? 9 : 6) : (g.bit(p) == 1 ? 7 : 8);
        return v;
    }
    private static int mod(long n, int m) { int r = (int) (n % m); return r == 0 ? m : r; }
    private int[] byNumbers(long u, long l, long mv) {
        return coinsOf(set.gua[set.tri[mod(l, 8)].bits() | set.tri[mod(u, 8)].bits() << 3], List.of(mod(mv, 6)));
    }

    private int[] cast(DivineRequest req, Lunar day, int hour, List<String> notes) {
        int[] v = new int[6];
        switch (req.method()) {
            case COIN -> {
                List<Integer> c = req.coins();
                if (c == null || c.size() != 6) throw ApiException.invalid("coins", "摇钱结果须为 6 爻");
                for (int i = 0; i < 6; i++) {
                    Integer x = c.get(i);
                    if (x == null || x < 6 || x > 9) throw ApiException.invalid("coins", "每爻应为 6、7、8、9");
                    v[i] = x;
                }
                return v;
            }
            case AUTO -> {
                for (int i = 0; i < 6; i++) { v[i] = 6; for (int k = 0; k < 3; k++) if (RND.nextBoolean()) v[i]++; }
                return v;
            }
            case TIME -> {
                int y = ZHI.indexOf(day.getYearZhi().charAt(0)) + 1, m = Math.abs(day.getMonth()), d = day.getDay(), s = y + m + d;
                notes.add("时间起卦沿用梅花易数法：年支数 " + y + " + 月数 " + m + " + 日数 " + d + " = " + s + "，除八取上卦；加时支数 "
                        + hour + " = " + (s + hour) + "，除八取下卦、除六取动爻。");
                return byNumbers(s, s + hour, s + hour);
            }
            case NUMBER -> {
                Long n1 = req.num1(), n2 = req.num2(), n3 = req.num3();
                Long[] ns = {n1, n2, n3};
                for (int i = 0; i < 3; i++)
                    if (ns[i] != null && (ns[i] < 1 || ns[i] > 999_999_999L)) throw ApiException.invalid("num" + (i + 1), "数字应为 1–999999999 的正整数");
                if (n1 == null) throw ApiException.invalid("num1", "请至少填写一个数字");
                String pre = "数字起卦沿用梅花易数口径：";
                if (n3 != null) {
                    if (n2 == null) throw ApiException.invalid("num2", "填写第三个数时需同时填写第二个数");
                    notes.add(pre + "三数分别除八取上卦、除八取下卦、除六取动爻。");
                    return byNumbers(n1, n2, n3);
                }
                if (n2 != null) {
                    notes.add(pre + "两数分别除八取上、下卦，两数加时支数 " + hour + " 除六取动爻。");
                    return byNumbers(n1, n2, n1 + n2 + hour);
                }
                notes.add(pre + "所报之数除八取上卦，时支数 " + hour + " 除八取下卦，两数之和除六取动爻。");
                return byNumbers(n1, hour, n1 + hour);
            }
            default -> {
                String k = clean(req.hexagramKey());
                if (k == null) throw ApiException.invalid("hexagramKey", "请选择本卦");
                Gua g = set.lookup.get(k.length() > 1 && k.endsWith("卦") ? k.substring(0, k.length() - 1) : k.toUpperCase(Locale.ROOT));
                if (g == null) throw ApiException.invalid("hexagramKey", "无法识别的卦");
                Set<Integer> mv = new TreeSet<>();
                if (req.movingLines() != null) for (Integer p : req.movingLines()) {
                    if (p == null || p < 1 || p > 6) throw ApiException.invalid("movingLines", "动爻应为 1–6");
                    if (!mv.add(p)) throw ApiException.invalid("movingLines", "动爻不能重复");
                }
                return coinsOf(g, mv);
            }
        }
    }

    // ------------------------------------------------------------ views

    private static String yy(int y) { return y == 1 ? "阳" : "阴"; }

    private Hexagram view(Board b, boolean changed) {
        Gua g = changed ? b.c : b.g;
        HexagramInfo i = g.info();
        List<Yao> ys = new ArrayList<>();
        List<Integer> bits = new ArrayList<>();
        for (int p = 1; p <= 6; p++) {
            Line x = changed ? b.changed[p - 1] : b.at(p);
            bits.add(x.yy);
            ChangeTo ch = null;
            if (!changed && x.to != null) {
                Line t = x.to;
                ch = new ChangeTo(p, yy(t.yy), t.yy, gan(t.stem), zhi(t.b), wx(t.e), t.qinName(), t.kong, t.po, STATES.get(t.mDelta),
                        stage(x.e, t.b), List.copyOf(x.rel));
            }
            Fushen fu = null;
            if (!changed) for (Line f : b.fu) if (f.pos == p) {
                String rel = Board.FEIFU.get(delta(x.e, f.e));
                fu = new Fushen(p, gan(f.stem), zhi(f.b), wx(f.e), f.qinName(), zhi(x.b), wx(x.e), x.qinName(), rel, set.tendencies.get(rel),
                        f.kong, f.po, STATES.get(f.mDelta), stage(f.e, b.d));
            }
            ys.add(new Yao(p, POS.get(p - 1), yy(x.yy), x.yy, changed ? null : x.value, !changed && x.moving, ch, gan(x.stem), zhi(x.b),
                    wx(x.e), x.qinName(), LIUSHEN.get(x.spirit), x.shi, x.ying, x.kong, x.po, x.ripo, x.andong, stage(x.e, b.d), fu,
                    STATES.get(x.mDelta), DELTA.get(x.dDelta), x.linM, x.linD, x.heD, x.chongD, changed && x.moving));
        }
        return new Hexagram(i.key(), g.id(), g.shortName(), g.fullName(), i.binary(), bits, g.up().view(), g.lo().view(), i.palace(),
                i.palace() + "宫", i.palaceElement(), g.roleName(), b.g.palace().name() + "宫" + wx(b.g.elem()),
                g.shi(), g.ying(), i.isLiuChong(), i.isLiuHe(), g.youhun(), g.guihun(), g.youhun(), g.guihun(), ys);
    }

    private static ShenRole shen(Analysis a, String role, int d) {
        int q = Analysis.shift(a.yq, d);
        List<Integer> ps = a.of(q).stream().map(x -> x.pos).toList();
        Line x = a.rep(q);
        return new ShenRole(role, LIUQIN.get(q), wx((a.ye + d) % 5), ps.isEmpty() && x != null ? List.of(x.pos) : ps,
                !ps.isEmpty(), ps.isEmpty() && x != null, x == null ? null : a.strength(x));
    }

    private static Yongshen yongshen(Analysis a, TopicInfo info, int def) {
        Line y = a.y;
        String st = a.strength(y), ms = STATES.get(y.mDelta), dr = DELTA.get(y.dDelta), tn = targetName(a.ctx.target());
        String basis = a.ctx.overridden() ? "指定以" + tn + "为用神" : info.title() + "专题默认以" + tn + "为用神";
        if (y.hidden) basis += "；本卦不现，取本宫首卦同位伏神";
        else if (a.cands.size() > 1) basis += a.ctx.zhu() ? Anonymizer.INSTANCE.text("；用神多现，依古卜先世应、次动兆、再有异取异") : "；用神多现，依通行次序先发动、次空破、再临世应";
        String where = y.hidden ? "伏于" + POS.get(y.pos - 1) + "之下" : "居" + POS.get(y.pos - 1);
        return new Yongshen(tn, y.qinName(), targetName(def), info.defaultYongshenText(), a.ctx.overridden(), basis, y.pos,
                y.hidden ? "FUSHEN" : "BEN_GUA", y.hidden, zhi(y.b), wx(y.e), LIUSHEN.get(y.spirit),
                a.cands.stream().map(x -> x.pos).toList(), shen(a, "原神", 4), shen(a, "忌神", 3), shen(a, "仇神", 2),
                st, st, st, ms, dr, a.score(y),
                "用神" + y.qinName() + zhi(y.b) + wx(y.e) + where + "，月令" + ms + "，日辰" + dr + "，综合为" + st + "。");
    }

    // ------------------------------------------------------------ reading

    private record Hit(Rule r, List<Integer> pos) {}

    private static boolean applies(Rule r, Analysis a) {
        if (r.when() == null) return false;
        if (r.topic() == null || r.topic().equals(a.ctx.topic())) return true;
        // 补充的通用取用规则在各专题下同样适用
        return r.module().equals("topicsSupplement") && r.topic().equals("general") && r.category().equals("yongshen");
    }

    Sections sections(Analysis main, Analysis alt) {
        Side mine = main.ctx.zhu() ? Side.ZHU : Side.STANDARD, theirs = main.ctx.zhu() ? Side.STANDARD : Side.ZHU;
        Map<String, List<Hit>> hits = new HashMap<>();
        for (Rule r : set.rules) {
            if (!applies(r, main)) continue;
            List<Integer> p = r.when().match(r.side() == theirs ? alt : main);
            if (p == null) continue;
            hits.computeIfAbsent(r.side() == Side.SHARED || r.side() == mine ? r.section() : "alt", k -> new ArrayList<>()).add(new Hit(r, p));
        }
        List<Conclusion> more = take(hits, "xiangInsights", mine);
        List<Conclusion> xi = insights(main);
        xi.addAll(more.subList(0, Math.min(more.size(), LIMIT - xi.size())));
        return new Sections(take(hits, "wangshuai", mine), take(hits, "dongbian", mine), withExtra(take(hits, "topicReadings", mine), main, "topicReadings"),
                take(hits, "yingqi", mine), withExtra(take(hits, "advanced", mine), main, "advanced"), xi, take(hits, "alt", theirs));
    }

    private List<Conclusion> withExtra(List<Conclusion> base, Analysis a, String section) {
        if (extra == null) return base;
        List<Conclusion> more = extra.match(a, section);
        if (more.isEmpty()) return base;
        List<Conclusion> o = new ArrayList<>(base);
        o.addAll(more);
        return o;
    }

    static final int FILLER = 3;

    /** 具体卦象命中 → 所选主体系（另说中为其相对的主体系）→ 古籍原典 → 指向具体角色者。 */
    static Comparator<Rule> ranking(Side primary) {
        return Comparator.<Rule>comparingInt(r -> r.order() >= FILLER ? 1 : 0)
                .thenComparingInt(r -> r.side() == primary ? 0 : 1)
                .thenComparingInt(r -> r.classic() ? 0 : 1)
                .thenComparingInt(Rule::order);
    }

    private static List<Conclusion> take(Map<String, List<Hit>> hits, String k, Side primary) {
        return hits.getOrDefault(k, List.of()).stream().sorted(Comparator.comparing(Hit::r, ranking(primary))).limit(LIMIT)
                .map(h -> h.r().view(h.pos())).toList();
    }

    private List<Conclusion> insights(Analysis a) {
        List<Conclusion> o = new ArrayList<>();
        Line y = a.y;
        Board b = a.b;
        o.add(set.xiang.get(LIUSHEN.get(y.spirit) + y.qinName()).view(y.pos));
        if (a.s != y) o.add(set.xiang.get(LIUSHEN.get(a.s.spirit) + a.s.qinName()).view(a.s.pos));
        o.add(set.xiang.get("pos" + y.pos).view(y.pos));
        o.add(set.xiang.get("zhi" + zhi(y.b)).view(y.pos));
        if (a.ctx.topic().equals("wealth") || a.ctx.topic().equals("career")) o.add(set.xiang.get("ind" + wx(y.e)).view(y.pos));
        if (b.guaShenPos.isEmpty()) o.add(set.xiang.get(b.fu.stream().anyMatch(f -> f.b == b.guaShen) ? "gs-04" : "gs-03").view(0));
        else {
            Line g = b.at(b.guaShenPos.get(0));
            if (g.shi || g.ying) o.add(set.xiang.get("gs-06").view(g.pos));
            if (g.kong || g.broken() || !a.bonds(g).isEmpty() || a.clashed(g)) o.add(set.xiang.get("gs-08").view(g.pos));
            if (g.moving) o.add(set.xiang.get("gs-09").view(g.pos));
        }
        return o;
    }
}
