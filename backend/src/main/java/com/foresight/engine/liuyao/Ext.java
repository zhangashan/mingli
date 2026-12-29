package com.foresight.engine.liuyao;

import com.foresight.dto.Liuyao.Tomb;
import com.foresight.engine.liuyao.Board.*;

import java.util.*;
import java.util.function.Predicate;

import static com.foresight.engine.liuyao.Gz.*;

/**
 * 第三批规则专用的特征视图。在 Analysis 的特征之上补充新字段与扩充取值，不改动基线规则所见的特征。
 * 键缺失表示未定义。
 */
final class Ext {
    static final String LINE_DUP = "#duplicateCount";
    static final Set<String> FIELDS = Set.of("liLayer generatesMover hasCompetingHe hurtInGua riyueHurt bianHurt multiMoverControls isTwoOnOneClash riyueKeHe riyueShengHeGen sanheElement heChongOrder hasRiyueRoot fuEmerge andonBorder kongRescue heTransforms zhangLayer riyueCombo benefitCount monthDayPattern monthHeKind extremeStrength yuanStrength yongHeShi isHaoHu isHuaHuai hasAndong sanheHasRiyue sanheCoreDown sanheKind isLinYear chongCoreWeak isTrueBian sideHeChong bianRiyueControlled bianRole jiMoving bondByRiyue clashAttackers sanhuiState isLinRiyue weakMoverControls strongStaticControls hasXing isMajorMatter tombShut changedInMoverTomb isLinSizhi inTombByMover yuepoUsable bothDupMoving isSuiPo dominantValue sideCutOff sizhiHold guaHeChongBroken sanheClashedBySizhi inFanyinOrFuyin sizhiBianhuai dayMonthHe yongStaticBianHas tuTombLc fuTombOpen branch shiStrength relationToHouse shiLiuqin position subscene liushen palaceScope liuqin guaName sanheLiuqin caiInMainOnly isBetween bothMoving fumuMoving changedLiuqin jishenActive movingLiuqinSet fumuAbsentOrKong combinesWith guanFuBothStrong dupHasOneKongPo yongDuplicateCount yingRole yongClashesShi jianyaoMoving guaOutlook yongLinkedToOther linksOtherThanShi shiYongBalanced yingLiuqin guanStatic yongLiuqin caiStrength zisunStrength yingMovesToHelpShi fumuKong changedToShi shiWithCaiSunSanhe toShi shiyingClose isKongPoFu relativeUnknown isActive shiImmobile caiWeakOrLost shiyingTongguan isHomeAnchor inBenGong isKongOrPo caiInYingTrigram caiSupportsShi guanFuBothDup hiddenUnderShi shiWeakSigns fumuAbsent yongKong trigram".split(" "));
    static final Set<String> STRENGTH_FIELDS = Set.of(("strength yongStrength shiStrength yuanStrength caiStrength zisunStrength "
            + "extremeStrength riyueCombo benefitCount hasRiyueRoot yongHasRiyueSupport monthDaySupport isOverStrong "
            + "isAndong isRipo monthState shiYongBalanced shiyingClose").split(" "));

    private final Analysis a;
    private final Board b;
    private final Line y, s, r;
    private final List<Line> movers, active;
    private final int[] sizhi;
    final Map<String, Object> g;
    final Map<Line, Map<String, Object>> lines = new LinkedHashMap<>(), changed = new LinkedHashMap<>();

    Ext(Analysis a) {
        this.a = a; b = a.b; y = a.y; s = a.s; r = a.r;
        movers = b.moves.stream().map(b::at).toList();
        active = Arrays.stream(b.l).filter(Ext::act).toList();
        sizhi = Arrays.stream(new int[]{a.ctx.yearBranch(), b.m, b.d, a.ctx.ask().hourBranch()}).filter(z -> z >= 0).toArray();
        g = new HashMap<>(a.g);
        buildGua();
        a.lines.forEach((x, base) -> {
            Map<String, Object> f = new HashMap<>(base);
            f.remove("horizon");
            f.putAll(g);
            if (!base.containsKey("duplicateCount")) f.remove("duplicateCount");
            own(base, f);
            buildLine(x, f);
            lines.put(x, f);
        });
        if (b.changed != null) for (Line c : b.changed) {
            Map<String, Object> f = new HashMap<>(g);
            buildChanged(b.at(c.pos), c, f);
            changed.put(c, f);
        }
    }

    boolean inScan(Line x, Condition.Scan scan, boolean fu) {
        return switch (scan) {
            case FOCUS -> x == y || x == s;
            case RELEVANT -> a.relevant(x);
            case WIDE -> !x.hidden || x == y;
            case SELECTED -> fu || !x.hidden || x == y;
        };
    }

    private static boolean act(Line x) { return x.moving || x.andong; }
    private static boolean still(Line x) { return !x.hidden && !act(x); }
    private static void put(Map<String, Object> f, String k, Object v) { if (v != null) f.put(k, v); }
    private boolean anyMover(Line self, Predicate<Line> p) { return movers.stream().anyMatch(m -> m != self && p.test(m)); }
    private boolean sz(IntPred p) { for (int z : sizhi) if (p.test(z)) return true; return false; }
    private interface IntPred { boolean test(int z); }
    private List<Line> vis(int q) { return a.of(q); }
    private boolean strongQ(int q) { return vis(q).stream().anyMatch(a::strong); }
    private boolean kongQ(int q) { return vis(q).stream().anyMatch(x -> x.kong); }
    private String roles(int e) {
        return switch (delta(e, a.ye)) {
            case 0 -> a.byQin ? "用神" : null;
            case 1 -> "原神"; case 2 -> "忌神"; case 3 -> "仇神"; default -> "耗护神";
        };
    }

    static List<String> horizons(String h) {
        return switch (h) {
            case "一日内", "数日", "一日至一月" -> List.of(h, "近期");
            case "一月至一年", "一年以上" -> List.of(h, "远期");
            default -> List.of(h);
        };
    }

    // ------------------------------------------------------------ gua
    private void buildGua() {
        var ctx = a.ctx;
        var ask = ctx.ask();
        g.remove("horizon");
        if (ask.horizon() != null) g.put("horizon", horizons(ask.horizon()));
        put(g, "dominantValue", ask.dominantValue());
        put(g, "isMajorMatter", ask.major());
        g.put("subscene", ask.subscenes());
        // 第三批以 yongInBenGua 专指本卦六爻现用神，可与「变出用神」并存
        g.put("yongInBenGua", !y.hidden);
        if (a.byQin && movers.stream().anyMatch(m -> m != y && m.to.q == a.yq && !m.rel("回头生") && !m.rel("回头克"))) g.put("changesInto", "用神");

        List<String> zt = new ArrayList<>();
        boolean other = a.traveler() || (ctx.overridden() && y != s && switch (ctx.topic()) {
            case "health", "general", "annual" -> true;
            case "lost_item" -> a.byQin && a.yq != 2;
            default -> false;
        });
        zt.add(other ? "主动代占" : "自占");
        if (ctx.question() != null && List.of("什么时候", "何时", "哪天", "多久", "几时", "何日", "归期").stream().anyMatch(ctx.question()::contains))
            zt.add("应期卦");
        g.put("zhanType", zt);

        List<String> sr = new ArrayList<>();
        if (isHe(s.b, r.b)) sr.add("合");
        if (isChong(s.b, r.b)) sr.add("冲");
        switch (delta(r.e, s.e)) {
            case 0 -> sr.add("比和");
            case 1, 4 -> sr.add("生");
            case 2 -> { sr.add("克"); sr.add("应克世"); }
            default -> { sr.add("克"); sr.add("世克应"); }
        }
        g.put("shiyingRelation", sr);
        if (y != s && ctl(s.e, a.ye)) g.put("yongToShi", List.of("无直接生克", "被克"));
        if (gen(a.ye, s.e)) g.put("shiRole", "泄神");
        put(g, "yingRole", a.role(r));
        g.put("guaName", b.g.shortName());
        g.put("shiLiuqin", s.qinName());
        g.put("yingLiuqin", r.qinName());
        g.put("yongLiuqin", y.qinName());
        g.put("shiStrength", a.strength(s));
        strengthOf("yuanStrength", Analysis.shift(a.yq, 4));
        strengthOf("caiStrength", 2);
        strengthOf("zisunStrength", 1);
        int dup = a.byQin ? a.cands.size() : 1;
        g.put("yongDuplicateCount", dup);
        g.put("dupHasOneKongPo", dup > 1 && a.cands.stream().anyMatch(c -> a.strong(c) && !c.kong && !c.po && !a.dCtl(c))
                && a.cands.stream().anyMatch(c -> c.kong || c.po));
        g.put("yongHeShi", y != s && y.moving && isHe(y.b, s.b));
        g.put("yongClashesShi", y != s && isChong(y.b, s.b));
        g.put("yongKong", y.kong);
        g.put("jiMoving", movers.stream().anyMatch(m -> ctl(m.e, a.ye)));
        g.put("shiYongBalanced", a.strength(s).equals(a.strength(y)));
        g.put("shiyingClose", a.strength(s).equals(a.strength(r)));
        g.put("relativeUnknown", ctx.target() == Analysis.YING);
        g.put("yongLinkedToOther", y != s && y != r && link(y, r));
        g.put("guaOutlook", (y == s || a.strong(y) || movers.stream().anyMatch(m -> gen(m.e, a.ye)))
                && !a.weak(y) && !a.dCtl(y) && !y.po ? "良好" : "不利");
        g.put("yingMovesToHelpShi", r.moving && (gen(r.e, s.e) || isHe(r.b, s.b)));
        g.put("shiImmobile", (!act(s) && !a.clashed(s)) || a.bound(s) || a.inTomb(s));
        g.put("shiyingTongguan", movers.stream().anyMatch(m -> m != s && m != r
                && ((gen(s.e, m.e) && gen(m.e, r.e)) || (gen(r.e, m.e) && gen(m.e, s.e))
                || ((gen(m.e, s.e) || isHe(m.b, s.b)) && (gen(m.e, r.e) || isHe(m.b, r.b))))));

        // 六亲动象
        Set<String> moving = new LinkedHashSet<>();
        movers.forEach(m -> moving.add(m.qinName()));
        g.put("movingLiuqinSet", moving);
        Set<String> pairs = new HashSet<>();
        for (String p : moving) for (String q : moving) if (!p.equals(q)) pairs.add(p + q);
        g.put("bothMoving", pairs);
        g.put("fumuMoving", moving.contains("父母"));
        g.put("fumuAbsent", vis(4).isEmpty());
        g.put("fumuKong", kongQ(4));
        g.put("fumuAbsentOrKong", vis(4).isEmpty() || kongQ(4));
        g.put("guanStatic", !vis(3).isEmpty() && !moving.contains("官鬼"));
        g.put("guanFuBothStrong", strongQ(3) && strongQ(4));
        g.put("guanFuBothDup", vis(3).size() > 1 && vis(4).size() > 1);
        g.put("jianyaoMoving", movers.stream().anyMatch(a::jian));
        if (!g.containsKey("jianyaoMove") && movers.stream().anyMatch(m -> a.jian(m) && m != y
                && (gen(m.e, s.e) || gen(m.e, r.e) || isHe(m.b, s.b) || isHe(m.b, r.b)))) g.put("jianyaoMove", "生合世应");
        Line cai = a.rep(2);
        g.put("caiWeakOrLost", cai == null || cai.hidden || a.weak(cai) || cai.kong || cai.po);
        g.put("caiInYingTrigram", vis(2).stream().anyMatch(c -> (c.pos <= 3) == (r.pos <= 3)));
        boolean dayCai = a.qinOf(b.d) == 2, monCai = a.qinOf(b.m) == 2;
        g.put("caiSupportsShi", s.q != 2 && ((dayCai && (s.dDelta == 1 || s.heD)) || (monCai && (s.mDelta == 1 || s.heM))
                || movers.stream().anyMatch(m -> m.q == 2 && (gen(m.e, s.e) || isHe(m.b, s.b)))));
        if (b.changed != null) {
            boolean main = !vis(2).isEmpty(), next = Arrays.stream(b.changed).anyMatch(c -> c.q == 2);
            if (main != next) g.put("caiInMainOnly", main ? "有主无变" : "无主有变");
        }

        // 冲合与四值
        boolean tr = heTransforms();
        g.put("heTransforms", tr);
        g.put("hasLiuhe", tr || movers.stream().anyMatch(m -> m.rel("化合") || anyMover(m, n -> isHe(m.b, n.b))));
        g.put("hasCompetingHe", competingHe());
        g.put("hasAndong", Arrays.stream(b.l).anyMatch(x -> x.andong));
        g.put("dayMonthHe", isHe(b.m, b.d));
        g.put("guaHeChongBroken", (b.g.liuhe() && Arrays.stream(b.l).anyMatch(x -> sz(z -> isChong(z, x.b))))
                || (b.g.liuchong() && Arrays.stream(b.l).anyMatch(x -> sz(z -> isHe(z, x.b)))));
        buildGroups();
    }

    private void strengthOf(String k, int q) {
        Line x = q == a.yq ? y : a.rep(q);
        if (x != null) g.put(k, a.strength(x));
    }

    private static boolean tombLink(Line p, Line q) {
        return (lvTomb(p.e, q.b) && p.b != q.b) || (lvTomb(q.e, p.b) && p.b != q.b);
    }

    private static boolean link(Line p, Line q) {
        return p != q && (gen(p.e, q.e) || gen(q.e, p.e) || isHe(p.b, q.b) || tombLink(p, q) || p.fei == q || q.fei == p);
    }

    /** 吕文艺墓库：水辰、火戌、金丑、木未，土兼辰戌。 */
    private static boolean lvTomb(int e, int z) { return e == 2 ? z == 4 || z == 10 : tomb(e) == z; }

    /** 六合化神五行；午未兼火土。 */
    private boolean hua(int z) {
        int k = Math.min(z, he(z));
        int[] hs = switch (k) {
            case 0 -> new int[]{2}; case 2 -> new int[]{0}; case 3 -> new int[]{1};
            case 4 -> new int[]{3}; case 5 -> new int[]{4}; default -> new int[]{1, 2};
        };
        for (int h : hs) if (transforms(h)) return true;
        return false;
    }

    private boolean transforms(int h) {
        int m = elem(b.m), d = elem(b.d);
        return (m == h && !ctl(d, h)) || (d == h && !ctl(m, h));
    }

    private boolean heTransforms() {
        for (Line m : movers) if ((m.rel("化合") || anyMover(m, n -> isHe(m.b, n.b))) && hua(m.b)) return true;
        return b.sanhe.stream().anyMatch(x -> x.formed() && transforms(x.e()));
    }

    private int liLayer(Line x) { return x.linM || x.linD ? 1 : act(x) ? 2 : 3; }

    private boolean competingHe() {
        // 日月同支而合一动爻
        if (b.m == b.d && movers.stream().anyMatch(m -> isHe(m.b, b.m))) return true;
        for (Line t : b.l) {
            if (!act(t)) continue;
            int top = 9, n = 0;
            for (Line o : b.l) {
                if (!isHe(o.b, t.b)) continue;
                int l = liLayer(o);
                if (l < top) { top = l; n = 1; } else if (l == top) n++;
            }
            if (n >= 2 && !(t.heM || t.heD)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ sanhe / sanhui
    private static boolean fills(int[] h, Collection<Integer> c) { return c.contains(h[0]) && c.contains(h[1]) && c.contains(h[2]); }

    private void buildGroups() {
        Group gr = a.main;
        if (gr != null) {
            int core = gr.bs()[1], ce = gr.e();
            g.put("sanheElement", wx(ce));
            if (gr.formed()) g.put("sanheLiuqin", LIUQIN.get(qin(b.g.elem(), ce)));
            g.put("sanheHasRiyue", gr.has(b.m) || gr.has(b.d));
            boolean down = ctl(elem(b.m), ce) && ctl(elem(b.d), ce);
            boolean rdHolds = core == b.m || core == b.d;
            for (Line m : movers) {
                if (m.b == core && (m.rel("回头克") || m.rel("化空") || m.rel("化破") || m.rel("化绝"))) down = true;
                if (!rdHolds && m.b != core && (isChong(m.b, core) || ctl(m.e, ce)) && a.strong(m)) down = true;
            }
            g.put("sanheCoreDown", down);
            g.put("chongCoreWeak", movers.stream().anyMatch(m -> isChong(m.b, core) && (a.weak(m) || a.bound(m) || m.rel("回头克"))));
            g.put("sanheClashedBySizhi", Arrays.stream(gr.bs()).anyMatch(z -> sz(o -> isChong(o, z))));
            g.put("shiWithCaiSunSanhe", gr.formed() && (a.member(gr, s) && (qin(b.g.elem(), ce) == 1 && gen(ce, s.e)
                    || vis(2).stream().anyMatch(c -> a.member(gr, c)) && vis(1).stream().anyMatch(c -> a.member(gr, c)))
                    || (qin(b.g.elem(), ce) == 1 && gen(ce, s.e))));
        } else {
            g.put("sanheClashedBySizhi", false);
            g.put("shiWithCaiSunSanhe", false);
        }
        g.put("sanheKind", sanheKind());

        String hui = "无";
        for (int[] h : new int[][]{{2, 3, 4, 0}, {5, 6, 7, 1}, {8, 9, 10, 3}, {11, 0, 1, 4}}) {
            Set<Integer> pool = new HashSet<>(List.of(b.m, b.d));
            boolean any = false;
            for (Line m : movers) if (m.b == h[0] || m.b == h[1] || m.b == h[2]) { pool.add(m.b); any = true; }
            if (!any || !fills(h, pool)) continue;
            if (helps(elem(b.m), h[3]) || helps(elem(b.d), h[3])) { hui = "成化"; break; }
            hui = "会而不化";
        }
        g.put("sanhuiState", hui);
    }

    private String sanheKind() {
        for (int[] h : SANHE) {
            for (Line m : movers) for (Line n : movers) {
                if (m != n && fills(h, Set.copyOf(List.of(m.b, m.to.b, n.b)))) return "变局";
            }
        }
        for (int[] h : SANHE) for (Line f : b.fu) for (Line m : movers) {
            if (m != f.fei && fills(h, Set.copyOf(List.of(f.b, f.fei.b, m.b)))) return "伏局";
        }
        Set<Integer> pool = new HashSet<>(List.of(b.m, b.d));
        active.forEach(x -> pool.add(x.b));
        for (int[] h : SANHE) {
            long k = active.stream().map(x -> x.b).filter(z -> z == h[0] || z == h[1] || z == h[2]).distinct().count();
            if (k >= 2 && fills(h, pool)) return "动局";
        }
        return "无";
    }

    // ------------------------------------------------------------ line
    /** 恢复被全卦同名键覆盖的逐爻值。 */
    private static void own(Map<String, Object> base, Map<String, Object> f) {
        f.put("hasLiuhe", base.get("hasLiuhe"));
        f.remove("changesInto");
    }

    private static boolean riyueHurt(Line x) {
        return (x.mDelta == 2 && x.dDelta >= 2) || (x.dDelta == 2 && x.mDelta >= 2);
    }

    private static int combo(int d) { return d <= 1 ? 0 : d == 2 ? 2 : 1; }

    private static String monthHeKind(int m) {
        return switch (m) { case 11, 4, 6 -> "生合"; case 1, 3, 5 -> "克合"; default -> "绊合"; };
    }

    private static int keHe(int z) {
        return switch (Math.min(z, he(z))) { case 0 -> 2; case 3 -> 1; case 5 -> 4; default -> -1; };
    }

    private boolean xingFull(Line x) {
        Set<Integer> pool = new HashSet<>(List.of(b.m, b.d));
        for (Line m : movers) if (m != x && m != x.fei) pool.add(m.b);
        if (x.to != null) pool.add(x.to.b);
        int[] tri = switch (x.b) { case 2, 5, 8 -> new int[]{2, 5, 8}; case 1, 10, 7 -> new int[]{1, 10, 7}; default -> null; };
        if (tri != null) { Set<Integer> all = new HashSet<>(pool); all.add(x.b); return fills(tri, all); }
        return pool.stream().anyMatch(z -> xing(x.b, z));
    }

    private List<String> toward(Line from, Line to) {
        List<String> o = new ArrayList<>();
        if (from != to) {
            if (gen(from.e, to.e)) o.add("生");
            if (ctl(from.e, to.e)) o.add("克");
            if (isChong(from.b, to.b)) o.add("冲");
            if (isHe(from.b, to.b)) o.add("合");
        }
        return o;
    }

    private String fuEmerge(Line x) {
        Line f = x.fei;
        if (!a.strong(x) || !(a.weak(f) || f.kong || f.broken() || f.chongD || a.mChong(f) || a.mCtl(f))) return "未出伏";
        if (f.po || f.chongD) return "强行出伏";
        boolean struck = x.mDelta == 2 || x.dDelta == 2 || x.po || x.chongD || ctl(f.e, x.e) || isChong(f.b, x.b)
                || anyMover(f, m -> ctl(m.e, x.e) || isChong(m.b, x.b) || ctl(m.to.e, x.e) || isChong(m.to.b, x.b));
        return struck ? "未出伏" : "自动出伏";
    }

    private boolean hurtInGua(Line x) {
        int lv = liLayer(x);
        if (lv == 1) return false;
        if (lv == 3) {
            if (x.hidden) return riyueHurt(x) || (ctl(x.fei.e, x.e) && a.strong(x.fei));
            if (active.stream().anyMatch(m -> ctl(m.e, x.e) && a.strong(m))) return true;
        } else {
            if (riyueHurt(x)) return true;
            if (active.stream().anyMatch(m -> m != x && liLayer(m) == 1 && ctl(m.e, x.e))) return true;
        }
        return !x.hidden && Arrays.stream(b.l).filter(o -> liLayer(o) == lv && ctl(o.e, x.e)).count() >= 2 && !a.strong(x);
    }

    private boolean multiCtl(Line x) {
        if (x.hidden || x.inSeason() || x.dayHelps() || x.rel("回头生")) return false;
        List<Line> atk = movers.stream().filter(m -> ctl(m.e, x.e)).toList();
        if (atk.size() < 2) return false;
        int ae = atk.get(0).e;
        if (x.to != null && (x.to.e == x.e || ctl(x.to.e, ae))) return false;
        return movers.stream().noneMatch(m -> m != x && (helps(m.e, x.e) || ctl(m.e, ae)));
    }

    private int dominant() {
        String v = a.ctx.ask().dominantValue();
        if (v == null) return -1;
        return switch (v) { case "年" -> a.ctx.yearBranch(); case "月" -> b.m; case "日" -> b.d; default -> a.ctx.ask().hourBranch(); };
    }

    private static boolean tie(Line m, Line t) { return isHe(m.b, t.b) || isChong(m.b, t.b) || tombLink(m, t); }

    private void buildLine(Line x, Map<String, Object> f) {
        Line t = x.to;
        boolean vis = !x.hidden;
        String tri = x.pos <= 3 ? "内卦" : "外卦";
        boolean home = vis && b.g.part(x.pos) == b.g.palace();
        f.put("branch", zhi(x.b));
        f.put("position", x.pos);
        f.put("liushen", LIUSHEN.get(x.spirit));
        f.put("liuqin", x.qinName());
        f.put("trigram", tri);
        // 伏神取自本宫首卦
        f.put("inBenGong", home || !vis);
        f.put("palaceScope", (home || !vis ? "本宫" : "他宫") + tri);
        f.put("isBetween", a.jian(x));
        f.put("isHomeAnchor", vis && (x.pos == 2 || x.pos == 3 || x.shi));
        f.put(LINE_DUP, vis ? a.of(x.q).size() : 0);
        boolean activeNow = !vis ? x.chongD && x.inSeason() : act(x);
        if (!vis) f.put("isAndong", activeNow);
        f.put("isActive", activeNow);
        f.put("isKongOrPo", x.kong || x.po);
        f.put("isKongPoFu", x.kong || x.po || !vis);
        f.put("shiWeakSigns", x.rel("化退神") || x.kong || x.po || a.clashed(x) || xing(x.b, b.d) || xing(x.b, b.m));
        Line h = b.at(2);
        if (vis && x != h) {
            if (isHe(x.b, h.b)) f.put("relationToHouse", "合");
            else if (isChong(x.b, h.b)) f.put("relationToHouse", "冲");
        }
        if (vis) {
            f.put("toShi", toward(x, s));
            Set<String> cw = new HashSet<>();
            for (Line o : b.l) if (isHe(o.b, x.b)) { cw.add(o.qinName()); if (o.ying) cw.add("应爻"); if (o.shi) cw.add("世爻"); }
            f.put("combinesWith", cw);
        }
        f.put("linksOtherThanShi", Arrays.stream(b.l).anyMatch(o -> o != s && o != x && (gen(x.e, o.e) || isHe(x.b, o.b) || tombLink(x, o) || x.fei == o))
                || b.fu.stream().anyMatch(o -> o.fei == x));
        f.put("jishenActive", x.mDelta == 2 || x.dDelta == 2 || a.dCtl(x));

        // 层次与日月
        f.put("liLayer", liLayer(x));
        f.put("generatesMover", still(x) && active.stream().anyMatch(m -> gen(x.e, m.e)));
        f.put("hurtInGua", hurtInGua(x));
        f.put("riyueHurt", riyueHurt(x));
        f.put("multiMoverControls", multiCtl(x));
        int mv = vis ? (int) movers.stream().filter(m -> isChong(m.b, x.b)).count() + (x.rel("化冲") ? 1 : 0) : 0;
        int hi = (x.po ? 1 : 0) + (x.chongD ? 1 : 0);
        f.put("isTwoOnOneClash", mv >= 2 || hi >= 2);
        f.put("clashAttackers", mv + hi);
        int kh = keHe(x.b);
        f.put("riyueKeHe", kh >= 0 && (x.heM || (x.heD && elem(b.m) != kh)));
        f.put("riyueShengHeGen", (x.heM || x.heD) && (x.b == 6 || x.b == 4 || x.b == 11));
        f.put("heChongOrder", order(x));
        f.put("hasRiyueRoot", x.inSeason() || x.dayHelps());
        f.put("andonBorder", !x.moving && vis && x.chongD && x.mDelta >= 3 && x.dDelta >= 3);
        int c1 = combo(x.mDelta), c2 = combo(x.dDelta);
        f.put("riyueCombo", switch (Math.min(c1, c2) * 3 + Math.max(c1, c2)) {
            case 0 -> "双助"; case 1 -> "一助一休"; case 2 -> "一助一克"; case 4 -> "双休"; case 5 -> "一克一休"; default -> "双克";
        });
        boolean mHelp = vis && anyMover(x, m -> helps(m.e, x.e));
        f.put("benefitCount", (x.inSeason() ? 1 : 0) + (x.dayHelps() ? 1 : 0) + (x.moving || mHelp ? 1 : 0)
                + (x.rel("回头生") || x.rel("化进神") ? 1 : 0));
        String pat = "";
        if (x.heM && x.chongD) pat = "月合日冲";
        else if (x.po && x.heD) pat = "月冲日合";
        else if ((x.heM && isChong(b.d, b.m)) || (x.po && isHe(b.d, b.m))) pat = "日解月";
        f.put("monthDayPattern", pat);
        f.put("monthHeKind", x.heM ? monthHeKind(b.m) : "");
        List<Integer> inf = new ArrayList<>(List.of(c1, c2));
        if (vis) for (Line m : movers) if (m != x) inf.add(combo(delta(m.e, x.e)));
        if (t != null) inf.add(combo(delta(t.e, x.e)));
        f.put("extremeStrength", inf.stream().allMatch(i -> i == 0) ? "旺极" : inf.stream().noneMatch(i -> i == 0) ? "弱极" : "无");
        f.put("isLinRiyue", x.linM || x.linD);
        int yb = a.ctx.yearBranch();
        if (yb >= 0) { f.put("isLinYear", x.b == yb); f.put("isSuiPo", isChong(x.b, yb)); }
        int hb = x.heD ? b.d : x.heM ? b.m : -1;
        f.put("bondByRiyue", hb < 0 ? "无" : Arrays.stream(b.l).anyMatch(o -> o.b == hb) ? "入卦" : "未入卦");

        List<String> rescue = new ArrayList<>();
        if (x.kong) {
            if (x.inSeason() || x.dayHelps()) rescue.add("日月");
            if (t != null && helps(t.e, x.e)) rescue.add("变爻");
            if (!x.moving && mHelp) rescue.add("动爻");
            if (!vis && helps(x.fei.e, x.e)) rescue.add("飞神");
        }
        f.put("kongRescue", rescue);
        String fe = vis ? null : fuEmerge(x);
        put(f, "fuEmerge", fe);
        if (!vis) f.put("hiddenUnderShi", x.fei == s);
        f.put("zhangLayer", vis ? (act(x) ? 3 : 4) : fe.equals("未出伏") ? 4 : 3);

        f.put("isHaoHu", x != y && gen(a.ye, x.e));
        f.put("weakMoverControls", vis && movers.stream().anyMatch(m -> ctl(m.e, x.e)
                && (m.po || (a.weak(m) && (a.faced(m, 9) || a.faced(m, 8) || a.inTomb(m))))));
        f.put("strongStaticControls", still(x) && a.weak(x) && Arrays.stream(b.l).anyMatch(o -> still(o) && ctl(o.e, x.e) && a.strong(o)));
        f.put("hasXing", xingFull(x));
        boolean shut = false;
        if (vis && x.b != tomb(x.e)) {
            for (Line m : movers) {
                int z = m == x ? x.to.b : m.b;
                if (z != tomb(x.e)) continue;
                shut |= isHe(z, b.d) || anyMover(m, n -> isHe(n.b, z));
            }
        }
        f.put("tombShut", shut);

        // 动变
        List<Object> rel = new ArrayList<>((List<?>) f.get("relations"));
        if (x.rel("化合")) rel.add("回头合");
        f.put("relations", rel);
        if (t != null) {
            f.put("bianHurt", riyueHurt(t));
            f.put("isHuaHuai", t.kong || t.po || x.rel("化绝"));
            f.put("bianRiyueControlled", t.mDelta == 2 && t.dDelta == 2);
            put(f, "bianRole", roles(t.e));
            f.put("changedLiuqin", t.qinName());
            f.put("changedToShi", toward(t, s));
            if (a.byQin && t.q == a.yq && !x.rel("回头生") && !x.rel("回头克")) f.put("changesInto", "用神");
        }
        f.put("inFanyinOrFuyin", vis && (x.rel("爻反吟") || x.rel("爻伏吟") || b.yin.stream().anyMatch(i -> i.part().equals(tri))));

        // 四值体系
        f.put("isLinSizhi", sz(z -> z == x.b));
        f.put("sizhiHold", x.moving && sz(z -> isHe(z, x.b) || isChong(z, x.b)));
        f.put("inTombByMover", anyMover(x, m -> m.b != x.b && lvTomb(x.e, m.b)));
        f.put("yuepoUsable", x.po && (x.moving || x.linD));
        f.put("bothDupMoving", a.byQin && a.cands.stream().filter(c -> c.moving).count() >= 2);
        if (x.moving && x != y && x != s) f.put("sideCutOff", tie(x, y) && !tie(x, s));
        int dom = dominant();
        if (dom >= 0) f.put("sizhiBianhuai", x.moving && x.b == dom && (x.rel("化冲") || x.rel("回头克") || lvTomb(x.e, t.b)));
        f.put("tuTombLc", x.e == 2 && (sz(z -> lvTomb(2, z)) || anyMover(x, m -> lvTomb(2, m.b)) || (t != null && lvTomb(2, t.b))));
        if (!vis) f.put("fuTombOpen", (sz(z -> lvTomb(x.e, z)) || anyMover(x, m -> lvTomb(x.e, m.b)))
                && (!act(x.fei) || x.fei.kong || x.fei.po));
    }

    /** 主卦 → 变卦 → 月令 → 日辰。 */
    private String order(Line x) {
        boolean he0 = !x.hidden && anyMover(x, m -> isHe(m.b, x.b)), ch0 = !x.hidden && anyMover(x, m -> isChong(m.b, x.b));
        boolean[][] seq = {{he0, ch0}, {x.rel("化合"), x.rel("化冲")}, {x.heM, x.po}, {x.heD, x.chongD}};
        for (int i = 0; i < seq.length; i++) {
            if (!seq[i][0] && !seq[i][1]) continue;
            if (seq[i][0] && seq[i][1]) return "";
            for (int k = i + 1; k < seq.length; k++) {
                if (seq[i][0] && seq[k][1]) return "先合后冲";
                if (seq[i][1] && seq[k][0]) return "先冲后合";
            }
            return "";
        }
        return "";
    }

    // ------------------------------------------------------------ changed side
    private void buildChanged(Line base, Line c, Map<String, Object> f) {
        boolean real = base.moving;
        f.put("isTrueBian", real);
        f.put("branch", zhi(c.b));
        f.put("element", wx(c.e));
        f.put("liuqin", c.qinName());
        f.put("position", c.pos);
        if (!real) {
            return;
        }
        f.put("zhangLayer", 2);
        f.put("strength", a.strength(c));
        f.put("sideHeChong", Arrays.stream(b.l).anyMatch(o -> o != base && (isHe(o.b, c.b) || isChong(o.b, c.b))));
        f.put("changedInMoverTomb", c.b != tomb(c.e) && movers.stream().anyMatch(m -> m.b == tomb(c.e)));
        f.put("yongStaticBianHas", a.byQin && !a.cands.isEmpty() && a.cands.stream().noneMatch(k -> k.moving)
                && base.q != a.yq && c.q == a.yq);
    }
}
