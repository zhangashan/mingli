package com.foresight.engine.feature;

import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.RelationAnalyzer;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** 位置、源流、清浊、形象、宫位、配偶、健康 (§11–12). */
final class LayoutEngine {
    private final ChartModel m;
    private final ChartFeatures f;
    LayoutEngine(ChartModel m) { this.m = m; this.f = m.f; }

    private static boolean adjacent(List<Integer> a, List<Integer> b) {
        for (int x : a) for (int y : b) if (Math.abs(x - y) == 1) return true;
        return false;
    }

    private boolean between(int a, int b, String g) {
        for (int i = Math.min(a, b) + 1; i < Math.max(a, b); i++) if (i != 2 && group(m.ganGod[i]).equals(g)) return true;
        return false;
    }

    /** Role-independent layout, needed before status evaluation. */
    void positional() {
        List<Integer> cai = m.stemsOfGroup("财"), yin = m.stemsOfGroup("印"), shi = m.stemsOfGroup("食伤");
        boolean sep = false;
        if (!cai.isEmpty() && !yin.isEmpty()) {
            sep = !adjacent(cai, yin);
            for (int c : cai) for (int y : yin) if (between(c, y, "官煞")) sep = true;
        }
        f.put("layout.caiYinSeparated", sep);
        f.put("layout.shiYinSeparated", !shi.isEmpty() && !yin.isEmpty() && !adjacent(shi, yin));

        List<Integer> shang = positionsOf("伤官"), guan = positionsOf("正官");
        boolean cb = false;
        if (!cai.isEmpty() && !shang.isEmpty() && !guan.isEmpty()) {
            for (int c : cai) for (int s : shang) for (int g : guan) {
                if ((s < c && c < g) || (g < c && c < s) || Math.abs(c - s) == 1 || Math.abs(c - g) == 1) cb = true;
            }
        }
        f.put("layout.caiBetweenShangGuan", cb);

        boolean comb = false;
        for (RelationAnalyzer.Pair p : m.rel.stemCombines) {
            if (p.a() == 2 || p.b() == 2) continue;
            String x = group(m.ganGod[p.a()]), y = group(m.ganGod[p.b()]);
            if ((x.equals("财") && y.equals("印")) || (x.equals("印") && y.equals("财"))) comb = true;
        }
        f.put("layout.caiYinCombined", comb);

        boolean hour = m.hasHour();
        f.put("layout.caiBeforeShang", hour && cai.stream().anyMatch(i -> i <= 1) && m.ganGod[3].equals("伤官"));
        f.put("layout.shiBeforeCai", hour && m.stemsOfGod("食神").stream().anyMatch(i -> i <= 1) && group(m.ganGod[3]).equals("财"));
        String yz = m.eOf(m.zhi[0]), mz = m.eOf(m.zhi[1]);
        f.put("layout.yearHelpsMonth", yz.equals(mz) || BaziTables.generates(yz, mz) || BaziTables.generates(m.eOf(m.gan[0]), m.eOf(m.gan[1])));
        f.put("layout.dayBranchGenerates", BaziTables.generates(m.eOf(m.t.mainStem(m.zhi[2])), m.dmE));

        int pCai = firstGroupPos("财"), pYin = firstGroupPos("印");
        f.put("layout.caiBeforeYin", pCai >= 0 && pYin >= 0 && pCai < pYin);
        f.put("layout.yinBeforeCai", pCai >= 0 && pYin >= 0 && pYin < pCai);
        int pSha = firstGodPos("七煞"), pShi = firstGodPos("食神");
        f.put("layout.shaBeforeShi", pSha >= 0 && pShi >= 0 && pSha < pShi);
        f.put("layout.shiBeforeSha", pSha >= 0 && pShi >= 0 && pShi < pSha);
        int pGuan = firstGodPos("正官"), pShang = firstGodPos("伤官");
        f.put("layout.guanBeforeShang", pGuan >= 0 && pShang >= 0 && pGuan < pShang);
        f.put("layout.shangBeforeGuan", pGuan >= 0 && pShang >= 0 && pShang < pGuan);
    }

    private int firstGroupPos(String g) {
        List<Integer> s = m.stemsOfGroup(g);
        if (!s.isEmpty()) return s.get(0);
        for (int i = 0; i < m.n; i++) if (group(m.zhiGod[i]).equals(g)) return i;
        return -1;
    }

    private int firstGodPos(String god) {
        List<Integer> s = m.stemsOfGod(god);
        if (!s.isEmpty()) return s.get(0);
        for (int i = 0; i < m.n; i++) if (m.zhiGod[i].equals(god)) return i;
        return -1;
    }

    /** Stem positions of a god; falls back to main-qi branches when it is not exposed. */
    private List<Integer> positionsOf(String god) {
        List<Integer> s = m.stemsOfGod(god);
        if (!s.isEmpty()) return s;
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < m.n; i++) if (m.zhiGod[i].equals(god)) l.add(i);
        return l;
    }

    private String zr(int i) { return m.role(m.zhiGod[i]); }
    private String gr(int i) { return m.role(m.ganGod[i]); }

    void rest() {
        boolean hour = m.hasHour();
        f.put("layout.lateHarm", hour && bad(gr(3)) && bad(zr(3)));
        f.put("layout.lateHelp", hour && (good(gr(3)) || good(zr(3))) && !bad(gr(3)) && !bad(zr(3)));
        boolean begin = false;
        if (hour && good(zr(3))) {
            String he = m.eOf(m.zhi[3]);
            begin = true;
            for (int i = 0; i < 2; i++) {
                if (bad(zr(i)) && BaziTables.controls(m.eOf(m.zhi[i]), he)) begin = false;
                if (bad(gr(i)) && BaziTables.controls(m.eOf(m.gan[i]), he)) begin = false;
            }
        }
        f.put("layout.beginEndGood", begin);
        int early = 0, late = 0;
        for (int i = 0; i < m.n; i++) {
            int v = sign(zr(i)) + (i == 2 ? 0 : sign(gr(i)));
            if (i < 2) early += v; else late += v;
        }
        String halves = early - late >= 2 ? "EARLY" : late - early >= 2 ? "LATE" : "EVEN";
        f.put("layout.lifeHalves", halves);
        f.put("layout.lifeHalvesName", switch (halves) { case "EARLY" -> "前半世"; case "LATE" -> "后半世"; default -> "前后均衡"; });

        int usefulCount = 0;
        for (ChartModel.God g : m.gods.values()) if (good(g.role) && g.present) usefulCount++;
        f.put("personality.usefulGodCount", usefulCount);

        boolean hourWeak = false;
        if (hour) {
            boolean cp = f.bool("pillars.hourZhi.clashed") || f.bool("pillars.hourZhi.punished");
            String he = m.eOf(m.t.mainStem(m.zhi[3])), me = m.eOf(m.t.mainStem(m.zhi[1]));
            boolean monthHelps = me.equals(he) || BaziTables.generates(me, he);
            hourWeak = cp || (m.sh(he) < 10.0 && !monthHelps);
        }
        f.put("pillars.hourZhi.weak", hourWeak);

        flow();
        purity();
        image();
        palaces();
        spouse();
        health();
    }

    private static int sign(String r) { return good(r) ? 1 : bad(r) ? -1 : 0; }

    private void flow() {
        ChartModel.Group src = null;
        for (ChartModel.Group g : m.groups.values()) {
            if (src == null || lv(g.level) > lv(src.level) || (lv(g.level) == lv(src.level) && g.share > src.share)) src = g;
        }
        List<String> chain = new ArrayList<>(List.of(src.name));
        String cur = src.name;
        while (chain.size() < 5 && m.grp(generates(cur)).present) { cur = generates(cur); chain.add(cur); }
        String blocker = null;
        for (int k = 1; k < chain.size() && blocker == null; k++) {
            ChartModel.Group g = m.grp(chain.get(k));
            ChartModel.Group killer = m.grp(controlledBy(g.name));
            if (killer.active && killer.share > g.share) blocker = killer.name;
        }
        f.put("flow.sourceName", src.name);
        f.put("flow.endName", cur);
        f.put("flow.blockerName", blocker);
        f.put("flow.result", blocker != null ? "BLOCKED" : chain.size() >= 2 && good(m.gRole(cur)) ? "GOOD" : "NONE");
    }

    private void purity() {
        int s = 0;
        if (m.status.equals("SUCCESS")) s += 2;
        if (m.status.equals("FAILURE")) s -= 2;
        if (!m.grp("官煞").mixed) s += 1;
        if (f.num("rel.chongCount") == 0) s += 1;
        if (f.bool("usefulGod.strong")) s += 1;
        if (m.groups.values().stream().anyMatch(g -> bad(g.role) && g.active && atLeast(g.level, "STRONG"))) s -= 2;
        List<Integer> yin = m.stemsOfGroup("印");
        if (adjacent(m.stemsOfGroup("财"), yin) || adjacent(m.stemsOfGroup("食伤"), yin)) s -= 1;
        f.put("purity.level", s >= 3 ? "CLEAR" : s <= -1 ? "TURBID" : "HALF");
    }

    private void image() {
        List<String> es = new ArrayList<>(BaziTables.ELEMENTS);
        es.sort(Comparator.comparingDouble(m::sh).reversed());
        String a = es.get(0), b = es.get(1);
        boolean two = m.sh(a) + m.sh(b) >= 85 && m.sh(a) >= 30 && m.sh(b) >= 30;
        f.put("image.twoQi", two);
        f.put("image.twoQiName", two ? ENAME.get(a) + ENAME.get(b) : null);
        List<RelationAnalyzer.Frame> frames = m.rel.formed();
        String frame = frames.isEmpty() ? null : frames.get(0).element();
        f.put("image.frameElement", frame);
        f.put("image.selfFrame", m.dmE.equals(frame));
        f.put("image.dominantForce", m.sh(a) >= 50);
        double x = m.sh(eShift(a, 2)), y = m.sh(eShift(a, 3));
        f.put("image.manyVsFew", m.sh(a) >= 45 && ((x > 0 && x <= 10) || (y > 0 && y <= 10)));
        Map<String, Integer> cnt = new HashMap<>();
        for (int i = 0; i < m.n; i++) cnt.merge(m.eOf(m.gan[i]), 1, Integer::sum);
        f.put("image.stemsUnrooted", cnt.entrySet().stream().anyMatch(e -> e.getValue() >= 3 && !m.elementRooted(e.getKey())));
        String role = "NONE";
        if (atLeast(m.grp("比劫").level, "STRONG") && m.strongBody()) {
            ChartModel.Group cai = m.grp("财"), gs = m.grp("官煞"), shi = m.grp("食伤"), yin = m.grp("印");
            if (cai.level.equals("WEAK") && gs.share <= cai.share && shi.share <= cai.share) role = "JUN";
            else if (gs.level.equals("WEAK")) role = "CHEN";
            else if (shi.level.equals("WEAK")) role = "MU";
            else if (yin.level.equals("WEAK")) role = "ZI";
        }
        f.put("image.role", role);
        f.put("image.woodMetal", m.sh("WOOD") >= 25 && m.sh("METAL") >= 25);
        f.put("image.waterFire", m.sh("WATER") >= 25 && m.sh("FIRE") >= 25);
    }

    private void palaces() {
        String killer = controlledBy(m.usefulGroup);
        for (int i = 0; i < 4; i++) {
            String k = "palaces." + POS[i] + ".";
            if (i >= m.n) { f.put(k + "damaged", false); f.put(k + "harmsUseful", false); continue; }
            f.put(k + "damaged", m.rel.has("CHONG", i) || m.rel.has("XING", i));
            boolean h = bad(zr(i)) && group(m.zhiGod[i]).equals(killer);
            if (i != 2 && bad(gr(i)) && group(m.ganGod[i]).equals(killer)) h = true;
            f.put(k + "harmsUseful", h);
        }
    }

    private void spouse() {
        ChartModel.Group gs = m.grp("官煞"), cai = m.grp("财"), bi = m.grp("比劫"), shi = m.grp("食伤");
        String g;
        if (m.chart.gender().name().equals("MALE")) g = "财";
        else if (gs.level.equals("EXCESS") && shi.present) g = "食伤";
        else if (gs.level.equals("WEAK") && cai.present) g = "财";
        else if (atLeast(bi.level, "STRONG") && !gs.present) g = "食伤";
        else if (atLeast(shi.level, "STRONG") && !cai.present && !gs.present) g = "印";
        else g = "官煞";
        ChartModel.Group s = m.grp(g);
        f.put("kin.spouse.group", g);
        f.put("kin.spouse.state", kinState(s, m.groupDamaged(g)));
        f.put("kin.spouse.conflictsUseful", s.present && (controls(g).equals(m.usefulGroup) || controls(m.usefulGroup).equals(g)));
    }

    static String kinState(ChartModel.Group g, boolean damaged) {
        if (good(g.role) && g.present && !damaged) return "GOOD";
        if (bad(g.role) || damaged) return "BAD";
        return "NEUTRAL";
    }

    private void health() {
        ChartModel.Group worst = null;
        for (ChartModel.Group g : m.groups.values()) if (bad(g.role) && (worst == null || g.share > worst.share)) worst = g;
        String organ = null, a = null, b = null;
        if (worst != null) {
            String ea = m.groupE(worst.name), eb = eShift(ea, 2);
            if (m.sh(ea) >= 25 && m.sh(eb) > 0 && m.sh(eb) < m.sh(ea)) {
                a = ENAME.get(ea); b = ENAME.get(eb);
                organ = switch (eb) { case "WOOD" -> "肝"; case "FIRE" -> "心"; case "EARTH" -> "脾"; case "METAL" -> "肺"; default -> "肾"; };
            }
        }
        f.put("health.organ", organ);
        f.put("health.harmfulElementName", a);
        f.put("health.targetElementName", b);
        String dom = f.str("elements.dominant");
        String imb = null, imbName = null;
        if (m.sh(dom) >= 40) { imb = dom + "_EXCESS"; imbName = ENAME.get(dom) + "气过旺"; }
        else for (String e : BaziTables.ELEMENTS) if (m.sh(e) <= 0) { imb = e + "_LACK"; imbName = ENAME.get(e) + "气不足"; break; }
        f.put("health.imbalance", imb);
        f.put("health.imbalanceName", imbName);
    }
}
