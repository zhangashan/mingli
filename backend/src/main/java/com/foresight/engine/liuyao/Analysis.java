package com.foresight.engine.liuyao;

import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.Board.*;

import java.util.*;
import java.util.function.Predicate;

import static com.foresight.engine.liuyao.Gz.*;

/** 依所选用神与体系，为一卦求值所需的全部特征。 */
final class Analysis {
    static final int SHI = -1, YING = -2;

    record Ctx(String topic, int target, boolean overridden, boolean zhu, String gender, String question,
               int yearBranch, boolean boundary, Ask ask) {
        Ctx(String topic, int target, boolean overridden, boolean zhu, String gender, String question, int yearBranch, boolean boundary) {
            this(topic, target, overridden, zhu, gender, question, yearBranch, boundary, Ask.NONE);
        }
    }

    /** 问事人补充的情境；null 表示未提供。 */
    record Ask(int hourBranch, List<String> subscenes, String dominantValue, Boolean major, String horizon) {
        static final Ask NONE = new Ask(-1, List.of(), null, null, null);
    }

    private Ext ext;

    Ext ext() {
        if (ext == null) ext = new Ext(this);
        return ext;
    }

    final Board b;
    final Ctx ctx;
    final Line y, s, r;
    final int yq, ye;
    final List<Line> cands;
    final boolean byQin;
    final Map<String, Object> g = new HashMap<>();
    final Map<Line, Map<String, Object>> lines = new LinkedHashMap<>();
    final Set<String> flags = new HashSet<>();
    final Map<String, List<Line>> subjects = new HashMap<>();
    final List<Group> groups;
    final Group main;

    Analysis(Board b, Ctx ctx) {
        this.b = b; this.ctx = ctx;
        s = b.shi(); r = b.ying();
        byQin = ctx.target() >= 0;
        if (byQin) {
            cands = of(ctx.target());
            y = cands.isEmpty() ? hidden(ctx.target()) : pick(cands);
        } else {
            y = ctx.target() == SHI ? s : r;
            cands = List.of(y);
        }
        yq = y.q; ye = y.e;
        groups = ctx.zhu() ? b.sanhe.stream().filter(x -> x.view().filler() == null && strictSanhe(x)).toList() : b.sanhe;
        main = groups.stream().filter(Group::formed).findFirst().orElse(groups.isEmpty() ? null : groups.get(0));
        for (Line x : b.l) lines.put(x, null);
        for (Line x : b.fu) lines.put(x, null);
        buildGua();
        for (Line x : lines.keySet()) {
            Map<String, Object> f = new HashMap<>(g);
            buildLine(x, f);
            lines.put(x, f);
        }
        buildFlags();
    }

    // ------------------------------------------------------------ selection

    List<Line> of(int q) { return Arrays.stream(b.l).filter(x -> x.q == q).toList(); }
    Line hidden(int q) { return b.fu.stream().filter(x -> x.q == q).findFirst().orElse(null); }
    int qinOf(int branch) { return qin(b.g.elem(), elem(branch)); }
    static int shift(int q, int d) { return (q + d + 5) % 5; }

    private boolean abnormal(Line x) { return x.linM || x.linD || x.heM || x.heD || x.po || x.chongD || x.kong || !x.tombs.isEmpty(); }
    private boolean hint(Line x) { return x.moving || x.andong || x.kong || x.broken(); }

    /** 通行：发动 → 空破 → 临世应；古卜：世应 → 动兆 → 有异取异。仍相近则取近世者。 */
    Line pick(List<Line> c) {
        if (c.isEmpty()) return null;
        Comparator<Line> cmp = ctx.zhu()
                ? Comparator.<Line>comparingInt(x -> x.shi || x.ying ? 0 : 1).thenComparingInt(x -> x.moving ? 0 : x.andong ? 1 : 2)
                    .thenComparingInt(x -> abnormal(x) ? 0 : 1)
                : Comparator.<Line>comparingInt(x -> x.moving ? 0 : 1).thenComparingInt(x -> x.kong || x.broken() ? 0 : 1)
                    .thenComparingInt(x -> x.shi ? 0 : x.ying ? 1 : 2);
        return c.stream().min(cmp.thenComparingInt(x -> Math.abs(x.pos - s.pos)).thenComparingInt(x -> x.pos)).get();
    }

    Line rep(int q) {
        if (byQin && q == yq) return y;
        Line x = pick(of(q));
        return x != null ? x : hidden(q);
    }

    /** 元素 e 相对用神的角色。 */
    String role(int e) {
        return switch (delta(e, ye)) {
            case 0 -> byQin ? "用神" : null;
            case 1 -> "原神";
            case 2 -> "忌神";
            case 3 -> "仇神";
            default -> null;
        };
    }
    String role(Line x) { return x == y ? "用神" : "用神".equals(role(x.e)) ? null : role(x.e); }

    // ------------------------------------------------------------ strength

    int score(Line x) {
        int a = x.inSeason() ? 1 : 0;
        if (x.mDelta == 2 || x.po) a--;
        return a + (x.dayHelps() ? 1 : 0) - (x.dDelta == 2 ? 1 : 0);
    }

    private boolean high(Line x) { return x.linM || x.linD || (x.heM && x.mDelta != 2) || (x.heD && !x.moving); }

    String strength(Line x) {
        if (ctx.zhu()) {
            if (x.po && !x.linD) return "衰";
            if (high(x)) return "旺";
        }
        int v = score(x);
        return v > 0 ? "旺" : v < 0 ? "衰" : "中和";
    }
    boolean strong(Line x) { return strength(x).equals("旺"); }
    boolean weak(Line x) { return strength(x).equals("衰"); }

    private boolean scattered(Line x) { return x.to != null && x.to.chongD && !x.to.inSeason(); }
    private boolean huitou(Line x) { return x.rel("回头生") || x.rel("回头克"); }

    String outcome(Line x) {
        if (x.to == null) return null;
        if (x.rel("回头生") || x.rel("化进神")) return "趋旺";
        if (x.rel("回头克") || x.rel("化退神") || x.rel("化绝") || x.rel("化破") || (ctx.zhu() && scattered(x))) return "趋弱";
        return null;
    }

    private boolean effective(Line m) {
        return m.moving && !(ctx.zhu() && ("趋弱".equals(outcome(m)) || m.shi));
    }

    private Line mover(Line t, Predicate<Line> p) {
        for (int i : b.moves) {
            Line m = b.at(i);
            if (m != t && effective(m) && p.test(m)) return m;
        }
        return null;
    }
    boolean mGen(Line t) { return !t.hidden && mover(t, m -> gen(m.e, t.e)) != null; }
    boolean mCtl(Line t) { return !t.hidden && mover(t, m -> ctl(m.e, t.e)) != null; }
    boolean mChong(Line t) { return !t.hidden && mover(t, m -> isChong(m.b, t.b)) != null; }
    boolean mHe(Line t) { return !t.hidden && mover(t, m -> isHe(m.b, t.b)) != null; }

    /** 与该爻相合之支。 */
    List<Integer> bonds(Line t) {
        List<Integer> o = new ArrayList<>();
        if (t.heD) o.add(b.d);
        if (t.heM) o.add(b.m);
        if (t.to != null && t.rel("化合")) o.add(t.to.b);
        if (!t.hidden) { Line m = mover(t, z -> isHe(z.b, t.b)); if (m != null) o.add(m.b); }
        return o;
    }
    /** 古卜以绊只施于动爻。 */
    boolean bound(Line t) {
        if (ctx.zhu() && !t.hidden && !t.moving) return false;
        return !bonds(t).isEmpty();
    }
    boolean clashed(Line t) { return t.chongD || t.po || mChong(t) || t.rel("化冲"); }
    List<Tomb> tombs(Line t) {
        if (t.hidden) return t.b != tomb(t.e) && b.d == tomb(t.e) ? List.of(new Tomb(t.pos, "日墓", zhi(b.d), null, null)) : List.of();
        return t.tombs;
    }
    boolean inTomb(Line t) { return !tombs(t).isEmpty(); }
    boolean support(Line t) { return t.dDelta == 1 || (t.hidden ? mover(t, m -> gen(m.e, t.e)) != null : mGen(t)) || t.rel("回头生"); }
    boolean dGen(Line t) { return mGen(t) || t.rel("回头生"); }
    boolean dCtl(Line t) { return mCtl(t) || t.rel("回头克"); }
    boolean faced(Line t, int st) {
        return stageOf(t.e, b.d) == st || (t.to != null && stageOf(t.e, t.to.b) == st) || (t.fei != null && stageOf(t.e, t.fei.b) == st);
    }
    boolean over(Line t) { return score(t) == 2 && (dGen(t) || of(t.q).size() > 1) && !dCtl(t); }
    boolean vweak(Line t) { return score(t) == -2 && !support(t); }
    boolean inGroup(Line t) { return !t.hidden && (!t.hidden && groups.stream().anyMatch(x -> x.formed() && member(x, t))); }
    boolean member(Group x, Line t) { return t.moving ? x.has(t.b) || x.has(t.to.b) : x.has(t.b); }
    private boolean strictSanhe(Group x) { return x.view().status().equals("全动三合") || pattern(x) != null; }
    private String pattern(Group x) {
        for (int[] p : new int[][]{{1, 3}, {4, 6}}) {
            Line a = b.at(p[0]), z = b.at(p[1]);
            if (!a.moving || !z.moving) continue;
            Set<Integer> pool = Set.copyOf(List.of(a.b, z.b, a.to.b, z.to.b));
            if ((x.has(a.b) || x.has(a.to.b)) && (x.has(z.b) || x.has(z.to.b)) && pool.containsAll(List.of(x.bs()[0], x.bs()[1], x.bs()[2])))
                return p[0] == 1 ? "内卦" : "外卦";
        }
        return null;
    }
    boolean jian(Line x) {
        if (x.hidden || x.shi || x.ying) return false;
        int k = (x.pos - s.pos + 6) % 6;
        return k == 1 || k == 2;
    }

    private String moveTrend(Line t) {
        if (dCtl(t) || "趋弱".equals(outcome(t))) return "趋弱";
        if (dGen(t) || "趋旺".equals(outcome(t)) || mover(t, m -> m.e == t.e) != null && !t.hidden) return "趋旺";
        return null;
    }
    private String yongTrend() {
        String t = moveTrend(y);
        if (t != null) return t;
        return strong(y) ? "趋旺" : weak(y) ? "趋弱" : "不旺";
    }
    private String shiTrend() {
        String t = moveTrend(s);
        if ("趋弱".equals(t)) return "受制";
        return t != null || s.inSeason() || s.dayHelps() ? "有兴" : "无扶";
    }

    boolean traveler() { return ctx.topic().equals("travel") && (ctx.ask().subscenes().contains("行人") || (ctx.overridden() && y != s)); }
    boolean selfAsk() { return !traveler(); }

    List<String> horizons() {
        if (ctx.ask().horizon() != null) return Ext.horizons(ctx.ask().horizon());
        return switch (ctx.topic()) {
            case "lost_item" -> List.of("近期", "数日", "一日至一月");
            case "travel", "auspicious_date", "cooperation" -> List.of("近期", "一日至一月");
            case "annual", "housing" -> List.of("远期", "一月至一年");
            default -> List.of();
        };
    }
    List<String> coreTopics() {
        return switch (ctx.topic()) {
            case "cooperation", "marriage" -> List.of("合作", "一般");
            case "wealth" -> List.of("求财");
            case "travel" -> List.of(traveler() ? "行人" : "出行");
            case "annual" -> List.of("一般", "趋势");
            default -> List.of("一般");
        };
    }

    private String compound() {
        List<Line> ms = b.moves.stream().map(b::at).filter(this::effective).toList();
        if (ms.size() < 2) return null;
        boolean gn = false, ct = false;
        for (Line a : ms) for (Line z : ms) { gn |= gen(a.e, z.e); ct |= ctl(a.e, z.e); }
        if (gn && (!ct || tg())) return "连续相生";
        return ct ? "相互对抗" : null;
    }
    private boolean tg() {
        int je = (ye + 3) % 5, ue = (ye + 4) % 5;
        return mover(null, m -> m.e == je) != null && mover(null, m -> m.e == ue && m != y) != null;
    }

    // ------------------------------------------------------------ features

    private void put(Map<String, Object> f, String k, Object v) { if (v != null) f.put(k, v); }

    private void buildGua() {
        int n = b.moves.size();
        g.put("step", LiuyaoLoader.ANY);
        g.put("motionLayer", LiuyaoLoader.ANY);
        g.put("movingCount", n);
        g.put("guaKind", n == 0 ? "静卦" : "动卦");
        g.put("horizon", horizons());
        g.put("topic", coreTopics());
        g.put("zhanType", selfAsk() ? "自占" : "主动代占");
        g.put("hasTongguan", tg());
        g.put("isLiuHe", b.g.liuhe());
        g.put("isLiuChong", b.g.liuchong());
        put(g, "chongheTransition", b.transition);
        put(g, "guaBecomes", (b.c == null ? b.g : b.c).chonghe());
        if (isHe(s.b, r.b)) g.put("shiyingRelation", "合");
        g.put("chongZhongFengHe", (b.g.liuchong() || isChong(s.b, r.b)) && (!bonds(y).isEmpty() || !bonds(s).isEmpty()));
        boolean fan = b.yin.stream().anyMatch(i -> i.type().equals("卦反吟")), fy = b.yin.stream().anyMatch(i -> i.type().equals("卦伏吟"));
        g.put("hasGuaFanyin", fan);
        g.put("hasGuaFuyin", fy);
        g.put("hasYin", !b.yin.isEmpty() || Arrays.stream(b.l).anyMatch(x -> x.rel("爻反吟") || x.rel("爻伏吟")));
        g.put("yongInFuyin", b.yin.stream().anyMatch(i -> i.type().equals("卦伏吟")
                && ((s.pos <= 3) == i.part().equals("内卦") || (!y.hidden && (y.pos <= 3) == i.part().equals("内卦")))));
        buildSanhe();

        g.put("duplicateCount", byQin ? cands.size() : 1);
        g.put("dupUndecidable", byQin && cands.size() > 1 && cands.stream().noneMatch(x -> x.shi || x.ying || hint(x) || abnormal(x)));
        g.put("yongInBenGua", !y.hidden || inChange());
        g.put("yongInRiyue", qinOf(b.d) == yq || qinOf(b.m) == yq);
        put(g, "shiRole", role(s));
        g.put("yongStrength", strength(y));
        g.put("yongTrend", yongTrend());
        if (y != s) g.put("shiTrend", shiTrend());
        String ys = y == s ? "同爻" : gen(ye, s.e) ? "生" : ctl(ye, s.e) ? "克" : "无直接生克";
        g.put("yongToShi", ys);
        g.put("yongIsMoving", effective(y));
        g.put("yongHasRiyueSupport", y.inSeason() || y.dayHelps());
        g.put("shiIsRootless", of(shift(s.q, 4)).isEmpty());
        g.put("shiIsBroken", s.broken());
        g.put("isMovingShi", s.moving);
        if (s.moving && byQin && s != y && s.to.q == yq && !huitou(s)) g.put("changesInto", "用神");
        g.put("shiBackControlledByYong", s.moving && s != y && byQin && s.to.q == yq && s.rel("回头克"));
        for (int p : List.of("cooperation", "marriage", "wealth").contains(ctx.topic()) ? b.moves : List.<Integer>of()) {
            Line m = b.at(p);
            if (!jian(m) || !effective(m) || m == y) continue;
            if (gen(m.e, s.e) || gen(m.e, r.e) || isHe(m.b, s.b) || isHe(m.b, r.b)) { g.put("jianyaoMove", "生合世应"); break; }
            if (!targets(m)) g.put("jianyaoMove", "无指向");
        }
        if (n == 0 && y != s) {
            Line u = rep(shift(yq, 4));
            if (ctl(s.e, ye)) g.put("staticWeakPoint", "世克用神");
            else if (u != null && weak(u)) g.put("staticWeakPoint", "原神衰弱");
        }
        if (n == 1) {
            Line m = b.at(b.moves.get(0));
            if ("原神".equals(role(m)) && "趋弱".equals(outcome(m))) g.put("soloMove", "原神化废");
        }
        g.put("isRareMotion", n >= 5);
        put(g, "compoundMode", compound());
        g.put("shiDayChong", s.chongD && y != s);
        g.put("yongHidden", y.hidden);
        g.put("timeBoundary", ctx.boundary());
        for (int p : new int[]{1, 4}) {
            boolean all = true;
            for (int i = p; i < p + 3; i++) all &= b.at(i).rel("化合");
            if (all) g.put("bondIsTrue", "全绊");
        }
        boolean opp = false;
        if (b.c != null) for (int p : new int[]{1, 4}) {
            String pair = b.g.part(p).name() + b.c.part(p).name();
            opp |= List.of("乾巽", "巽乾", "震兑", "兑震", "艮坤", "坤艮", "离坎", "坎离").contains(pair);
        }
        g.put("houtianOpp", opp);
        g.put("twoMovingClash", b.actions.stream().anyMatch(a -> a.targetMoving() && a.relations().contains("冲")));
    }

    private boolean inChange() { return byQin && b.moves.stream().anyMatch(p -> b.at(p).to.q == yq); }

    private void buildSanhe() {
        g.put("hasSanhe", !groups.isEmpty());
        for (Group x : b.sanhe) {
            if (x.view().status().equals("动变三合") && pattern(x) != null) g.put("sanhePattern", pattern(x));
            if (x.view().status().equals("虚一待用") && b.moves.size() >= 2) {
                int miss = zi(x.view().filler());
                long dn = b.moves.stream().filter(p -> x.has(b.at(p).b)).map(p -> b.at(p).b).distinct().count();
                if (dn == 2 && Arrays.stream(b.l).anyMatch(t -> !t.moving && t.b == miss)) g.put("sanheStaticOne", true);
            }
        }
        g.put("sanheFormed", main != null && main.formed());
        if (main == null) return;
        g.put("sanheStatus", main.view().status());
        boolean dup = false, clash = false, kong = false;
        for (int z : main.bs()) {
            int cnt = 0;
            for (int p : b.moves) { if (b.at(p).b == z) cnt++; if (b.at(p).to.b == z) cnt++; }
            dup |= cnt > 1;
            kong |= b.kong(z);
            clash |= isChong(z, b.d) || isChong(z, b.m) || b.moves.stream().anyMatch(p -> isChong(b.at(p).b, z));
        }
        g.put("sanheHasKong", kong);
        g.put("sanheHasDuplicate", dup);
        g.put("sanheClashed", clash);
        g.put("sanheToYong", DELTA.get(delta(main.e(), ye)));
        g.put("sanheCoreStrong", inSeason(b.m, main.e()));
        int ce = main.e();
        g.put("sanheSuppressed", !inSeason(b.m, ce) && (ctl(elem(b.m), ce) || ctl(elem(b.d), ce))
                && b.moves.stream().anyMatch(p -> ctl(b.at(p).e, ce)));
        g.put("shiyongInSanhe", main.formed() && s != y && member(main, s) && !y.hidden && member(main, y)
                && !ctl(ce, ye) && !s.rel("回头克"));
    }

    private boolean act(Line m, Line t) {
        return m != t && !t.hidden && (gen(m.e, t.e) || ctl(m.e, t.e) || isChong(m.b, t.b) || isHe(m.b, t.b)
                || (!t.moving && m.b == tomb(t.e) && t.b != m.b));
    }
    private boolean targets(Line m) { return act(m, y) || act(m, s) || mover(m, z -> gen(m.e, z.e) && (gen(z.e, ye) || gen(z.e, s.e))) != null; }

    private void buildLine(Line x, Map<String, Object> f) {
        List<String> roles = new ArrayList<>();
        String ro = role(x);
        if (ro != null) roles.add(ro);
        if (x.shi) roles.add("世爻");
        if (x.ying) roles.add("应爻");
        f.put("role", roles);
        String st = strength(x);
        f.put("strength", st);
        f.put("monthState", STATES.get(x.mDelta));
        f.put("monthRelation", DELTA.get(x.mDelta));
        f.put("dayRelation", DELTA.get(x.dDelta));
        f.put("monthControls", x.mDelta == 2);
        f.put("monthSupports", x.inSeason());
        f.put("dayControls", x.dDelta == 2);
        f.put("isLinMonth", x.linM);
        f.put("isLinDay", x.linD);
        f.put("isDayHe", x.heD);
        f.put("isMonthHe", x.heM);
        f.put("isDayChong", x.chongD);
        if (x.inSeason() && x.dayHelps()) f.put("monthDaySupport", "both");
        else if ((x.inSeason() && x.dDelta == 2) || (x.mDelta == 2 && x.dayHelps())) f.put("monthDaySupport", "split");
        f.put("monthSupportWithChangsheng", x.mDelta == 1 && stageOf(x.e, b.m) == 0);
        f.put("hasSupport", support(x) || (ctx.zhu() && (x.linM || x.linD)));
        List<String> ne = new ArrayList<>();
        if (x.inSeason()) ne.add("旺相");
        if (x.moving) ne.add("发动");
        if (x.dayHelps()) ne.add("得日生扶");
        f.put("nonEmpty", ne);
        f.put("isXunkong", x.kong);
        f.put("isYuepo", x.po);
        f.put("isAndong", x.andong);
        f.put("isRipo", x.ripo);
        f.put("isBroken", x.broken());
        f.put("isMoving", x.moving);
        f.put("element", wx(x.e));
        f.put("isFushen", x.hidden);
        List<String> rel = new ArrayList<>(x.rel);
        if (x.to != null) {
            Line t = x.to;
            boolean outerUp = t.linM || t.linD || t.heM;
            if (outerUp && !huitou(x) && !x.rel("化冲") && !x.rel("化合") && !x.rel("化墓")) rel.add("化临旺");
            f.put("changedRestrained", t.mDelta == 2 || t.dDelta == 2 || t.heD || t.heM);
            f.put("changedKongOrPo", t.kong || t.po);
            f.put("moveFunction", x.shi || (x == y && !gen(x.e, s.e) && !ctl(x.e, s.e)) ? "终端" : "作用他爻");
            put(f, "changeOutcome", outcome(x));
            f.put("targetsShiyong", targets(x));
            boolean up = x.rel("回头生") || x.rel("化进神"), dn = x.rel("回头克") || x.rel("化退神") || x.rel("化绝");
            f.put("hasInnerOuterConflict", (up && t.po) || (dn && (t.linM || t.linD)));
            f.put("jinTuiOneWeak", x.inSeason() != t.inSeason());
            if (t.chongD) f.put("bianDayChong", t.inSeason() ? "旺冲" : "衰冲");
            if (x.rel("爻反吟")) f.put("fanyinKind", x.rel("回头克") ? "冲克" : "纯冲");
        }
        f.put("relations", rel);
        f.put("hasHuitou", huitou(x));
        f.put("isJinTui", x.rel("化进神") || x.rel("化退神"));
        f.put("canControlMoving", !x.hidden && mover(x, m -> ctl(x.e, m.e)) != null);
        f.put("movingControlsMe", mCtl(x));
        f.put("movingGeneratesMe", mGen(x));
        f.put("actsAsTongguan", gen(x.e, ye) && mover(x, m -> ctl(m.e, ye)) != null);
        List<Integer> bd = bonds(x);
        f.put("hasLiuhe", !bd.isEmpty());
        f.put("isBound", bound(x));
        f.put("bondClashed", bound(x) && clashed(x));
        if (bd.stream().anyMatch(z -> gen(elem(z), x.e))) f.put("bondType", "生合");
        f.put("isClashed", clashed(x));
        List<String> tt = new ArrayList<>(tombs(x).stream().map(Tomb::type).toList());
        f.put("inTomb", !tt.isEmpty());
        if (x.moving && x.b != tomb(x.e) && b.moves.stream().anyMatch(p -> p != x.pos && b.at(p).b == tomb(x.e))) tt.add("动墓");
        f.put("tombTypes", tt);
        f.put("tombDisabled", x.tombs.stream().anyMatch(t -> !t.type().equals("日墓")
                && (b.kong(zi(t.tomb())) || b.yuepo(zi(t.tomb())) || "趋弱".equals(outcome(b.at(t.fromPosition()))))));
        f.put("isMonthTomb", b.m == tomb(x.e) && x.b != b.m);
        f.put("isTombBranch", isTombBranch(x.b));
        f.put("isOverStrong", over(x));
        f.put("facesJue", faced(x, 9));
        f.put("stage", faced(x, 9) ? "绝" : stage(x.e, b.d));
        f.put("monthRescues", (x.heM || x.linM) && x.chongD);
        if (x == y && byQin) {
            f.put("dupHasShiying", cands.stream().anyMatch(c -> c.shi || c.ying));
            f.put("dupHasMoving", cands.stream().anyMatch(c -> c.moving || c.andong));
            f.put("dupHasAbnormal", cands.stream().anyMatch(this::abnormal));
            f.put("duplicatesSimilar", cands.size() == 2 && cands.stream().noneMatch(this::hint));
        } else f.remove("duplicateCount");
        if (x.hidden) {
            f.put("feifuRelation", Board.FEIFU.get(delta(x.fei.e, x.e)));
            put(f, "feiTrend", moveTrend(x.fei));
            f.put("movingGeneratesFu", mover(x, m -> gen(m.e, x.e)) != null);
            f.put("feiDisabled", x.fei.kong || x.fei.broken());
        }
        if (high(x) && !x.po && (x.mDelta == 2 || x.dDelta == 2)) f.put("highLowConflict", "高旺低衰");
        else if (x.po && x.dayHelps() && !x.linD) f.put("highLowConflict", "高衰低旺");
        f.put("monthDualMeaning", (x.po && x.e == 2) || (x.heM && x.mDelta == 2));
        f.put("isClashWithControl", (x.po && x.mDelta == 2) || (x.chongD && x.dDelta == 2));
        f.put("hasYuqi", yuqi(b.m, x.e));
        f.put("selfWeakens", mCtl(x) || x.rel("回头克") || x.rel("化墓") || x.rel("化绝"));
        f.put("shiHasSupport", !mCtl(s) && (s.inSeason() || s.dayHelps()));
        boolean still = !x.moving && !x.hidden;
        f.put("moveClashPure", still && mover(x, m -> isChong(m.b, x.b) && !ctl(m.e, x.e)) != null);
        f.put("movePullPure", still && mover(x, m -> isHe(m.b, x.b) && !gen(m.e, x.e) && !ctl(m.e, x.e)) != null);
        f.put("inSanhe", inGroup(x));
        int sg = stageOf(x.e, b.d);
        f.put("stageConflict", (sg == 0 && x.dDelta == 2) || (sg == 9 && (x.chongD || x.dDelta == 1)) || (sg == 8 && (x.dDelta == 1 || x.dDelta == 2)));
    }

    // ------------------------------------------------------------ trigger vocabulary

    static final Set<String> SUBJECTS = Set.of("Y", "S", "R", "U", "J", "N", "M", "X", "Z", "C", "G", "F", "P1", "P2", "P3", "P4", "P5", "P6");
    static final Set<String> ATTRS = Set.of("andong any at2 bound boundRD broken chongD clash ctl dchong dctl dead dgen dhe di dup feiBound feiS feiX feiZ genHeR genHeS has hasFu hctl heD heM heR hgen hidden hjue hkong hmu hpo hurt inSanhe isC isJ isY jin jt jue kong lin linD linM mid move moveToRGen moveToSCtl moveZhuque multiIll noc over po qi ren ripo ruo shi still support tian toRGen toSCtl toSGen tomb truekong tui visible vweak wang wangkong wangmove water xing yearClash anyYearRel".split(" "));
    static final Set<String> FLAGS = Set.of("always baihu chain changedG chongToChong chongToHe earthJin earthTomb fanyin fuyin guashen guihun hasMove heToChong liuchong liuhe male many multi neutralChange noSpouse p5ChongHome pure rGenS sCtlR sameBranch sanhe selfAsk shiIntoYJ solo soloStatic spouse srChong srCtl srGen srHe srSame static swapYJ threeMix travel traveler yongInChange youhun".split(" "));

    boolean attr(Line x, String a) {
        boolean other = x != s;
        return switch (a) {
            case "any" -> true;
            case "wang" -> strong(x); case "ruo" -> weak(x); case "mid" -> strength(x).equals("中和");
            case "qi" -> !weak(x); case "over" -> over(x); case "vweak", "dead" -> vweak(x);
            case "has" -> dGen(x) || support(x); case "support" -> x.dayHelps() || x.inSeason();
            case "noc" -> !dCtl(x); case "ctl" -> dCtl(x) || x.dDelta == 2 || x.mDelta == 2;
            case "dgen" -> dGen(x); case "dctl" -> dCtl(x); case "hurt" -> dCtl(x);
            case "dchong" -> mChong(x); case "dhe" -> mHe(x);
            case "move" -> x.moving; case "still" -> !x.moving && !x.andong; case "andong" -> x.andong;
            case "wangmove" -> x.moving && strong(x);
            case "kong" -> x.kong; case "po" -> x.po; case "ripo" -> x.ripo; case "broken" -> x.broken();
            case "wangkong" -> x.kong && strong(x);
            case "truekong" -> x.kong && weak(x) && !x.moving && !support(x);
            case "tomb" -> inTomb(x); case "jue" -> faced(x, 9); case "inSanhe" -> inGroup(x);
            case "bound" -> bound(x); case "boundRD" -> x.heD || x.heM; case "clash" -> clashed(x);
            case "heD" -> x.heD; case "heM" -> x.heM; case "linD" -> x.linD; case "linM" -> x.linM; case "lin" -> x.linD || x.linM;
            case "chongD" -> x.chongD;
            case "yearClash" -> ctx.yearBranch() >= 0 && isChong(ctx.yearBranch(), x.b);
            case "anyYearRel" -> x.linM || x.linD || x.po || x.chongD || x.heD || x.heM
                    || (ctx.yearBranch() >= 0 && (isChong(ctx.yearBranch(), x.b) || isHe(ctx.yearBranch(), x.b)));
            case "xing" -> xing(x.b, b.d) || xing(x.b, b.m);
            case "shi" -> x.shi; case "isY" -> x == y; case "isJ" -> ctl(x.e, ye); case "isC" -> ctl(ye, x.e);
            case "toSGen" -> other && gen(x.e, s.e); case "toSCtl" -> other && ctl(x.e, s.e);
            case "toRGen" -> x != r && gen(x.e, r.e);
            case "moveToSCtl" -> other && x.moving && ctl(x.e, s.e);
            case "moveToRGen" -> x != r && x.moving && gen(x.e, r.e);
            case "genHeS" -> other && (gen(x.e, s.e) || isHe(x.b, s.b));
            case "genHeR" -> x != r && (gen(x.e, r.e) || isHe(x.b, r.b));
            case "heR" -> x != r && isHe(x.b, r.b);
            case "hidden" -> x.hidden; case "visible" -> !x.hidden; case "dup" -> of(x.q).size() > 1;
            case "feiS" -> x.hidden && x.fei.shi; case "feiX" -> x.hidden && x.fei.q == 0; case "feiZ" -> x.hidden && x.fei.q == 1;
            case "feiBound" -> x.hidden && !bonds(x.fei).isEmpty();
            case "hasFu" -> !x.hidden && b.fu.stream().anyMatch(z -> z.fei == x);
            case "jin" -> x.rel("化进神"); case "tui" -> x.rel("化退神"); case "jt" -> x.rel("化进神") || x.rel("化退神");
            case "hgen" -> x.rel("回头生"); case "hctl" -> x.rel("回头克"); case "hkong" -> x.rel("化空");
            case "hpo" -> x.rel("化破"); case "hmu" -> x.rel("化墓"); case "hjue" -> x.rel("化绝");
            case "moveZhuque" -> x.moving && LIUSHEN.get(x.spirit).equals("朱雀");
            case "multiIll" -> (x.kong ? 1 : 0) + (clashed(x) ? 1 : 0) + (bound(x) ? 1 : 0) + (inTomb(x) ? 1 : 0) + (dCtl(x) ? 1 : 0) >= 2;
            case "at2" -> !x.hidden && x.pos == 2;
            case "di" -> x.pos <= 2; case "ren" -> x.pos == 3 || x.pos == 4; case "tian" -> x.pos >= 5;
            case "water" -> x.e == 4;
            default -> throw new IllegalStateException(a);
        };
    }

    private void flag(String k, boolean v) { if (v) flags.add(k); }

    private List<Line> subj(int q) {
        List<Line> o = of(q);
        if (o.isEmpty()) { Line h = hidden(q); return h == null ? List.of() : List.of(h); }
        return o;
    }

    private void buildFlags() {
        subjects.put("Y", List.of(y)); subjects.put("S", List.of(s)); subjects.put("R", List.of(r));
        subjects.put("U", subj(shift(yq, 4))); subjects.put("J", subj(shift(yq, 3)));
        String names = "XZCGF";
        for (int q = 0; q < 5; q++) subjects.put(names.substring(q, q + 1), subj(q));
        List<Line> ms = b.moves.stream().map(b::at).toList();
        subjects.put("M", ms);
        subjects.put("N", Arrays.stream(b.l).filter(this::jian).toList());
        for (Line x : b.l) subjects.put("P" + x.pos, List.of(x));
        int n = ms.size();
        boolean spouse = byQin && (yq == 2 || yq == 3);
        flag("always", true);
        flag("multi", byQin && cands.size() > 1);
        flag("hasMove", n > 0); flag("static", n == 0); flag("solo", n == 1); flag("soloStatic", n == 5); flag("many", n >= 3);
        flag("liuchong", b.g.liuchong()); flag("liuhe", b.g.liuhe()); flag("pure", b.g.pure());
        flag("youhun", b.g.youhun()); flag("guihun", b.g.guihun());
        flag("chongToHe", "六冲变六合".equals(b.transition)); flag("heToChong", "六合变六冲".equals(b.transition));
        flag("chongToChong", "六冲变六冲".equals(b.transition));
        flag("fanyin", (boolean) g.get("hasGuaFanyin") || ms.stream().anyMatch(m -> m.rel("爻反吟")));
        flag("fuyin", (boolean) g.get("hasGuaFuyin") || ms.stream().anyMatch(m -> m.rel("爻伏吟")));
        flag("guashen", !b.guaShenPos.isEmpty());
        flag("srGen", gen(s.e, r.e) || gen(r.e, s.e)); flag("srCtl", ctl(s.e, r.e) || ctl(r.e, s.e));
        flag("srHe", isHe(s.b, r.b)); flag("srChong", isChong(s.b, r.b)); flag("srSame", s.e == r.e);
        flag("sCtlR", ctl(s.e, r.e)); flag("rGenS", gen(r.e, s.e));
        flag("male", yq == 2 && spouse && !"F".equals(ctx.gender()));
        flag("spouse", spouse); flag("noSpouse", !spouse);
        flag("p5ChongHome", isChong(b.at(5).b, b.at(2).b));
        flag("traveler", traveler()); flag("selfAsk", selfAsk()); flag("travel", ctx.topic().equals("travel"));
        flag("baihu", Arrays.stream(b.l).anyMatch(x -> LIUSHEN.get(x.spirit).equals("白虎") && (x.shi || (x.moving && ctl(x.e, s.e)))));
        flag("yongInChange", inChange());
        flag("changedG", ms.stream().anyMatch(m -> m.q != 3 && m.to.q == 3));
        flag("earthTomb", b.tombs.stream().anyMatch(t -> b.at(t.position()).e == 2));
        flag("earthJin", ms.stream().anyMatch(m -> m.e == 2 && m.rel("化进神") && m.rel("化墓") && weak(m)));
        flag("neutralChange", ms.stream().anyMatch(m -> delta(m.e, m.to.e) != 3 && delta(m.e, m.to.e) != 4 && !m.rel("化合") && !m.rel("化冲") && m.b != m.to.b));
        flag("threeMix", n == 3 && ms.stream().anyMatch(a -> ms.stream().anyMatch(c -> ctl(a.e, c.e)) && ms.stream().anyMatch(c -> gen(a.e, c.e))));
        flag("chain", "连续相生".equals(g.get("compoundMode")));
        flag("sameBranch", Arrays.stream(b.l).map(x -> x.b).distinct().count() < 6);
        flag("sanhe", main != null && main.formed());
        boolean neutral = s.moving && byQin && s != y && !huitou(s);
        flag("shiIntoYJ", neutral && (s.to.q == yq || ctl(s.to.e, ye)));
        flag("swapYJ", byQin && ms.stream().anyMatch(m -> (m == y && ctl(m.to.e, ye)) || (ctl(m.e, ye) && m.to.q == yq)));
    }

    /** 与本问相关、值得逐条列出的爻。 */
    boolean relevant(Line x) {
        return x == y || x.shi || x.ying || x.moving || (!x.hidden && (gen(x.e, ye) || ctl(x.e, ye)));
    }
}
