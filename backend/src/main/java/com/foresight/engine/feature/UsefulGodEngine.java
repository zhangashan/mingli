package com.foresight.engine.feature;

import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.RelationAnalyzer;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** 用神、相神与喜忌 (§9) and the 通关 pre-computation (§11.2). */
final class UsefulGodEngine {
    private static final Map<String, String> XIANG = new HashMap<>();
    static {
        String[][] rows = {
                {"官用财", "财"}, {"官佩印", "印"}, {"官带伤用印", "印"},
                {"财旺生官", "正官"}, {"财用食生", "食神"}, {"财格佩印", "印"}, {"财带伤官", "伤官"}, {"财带七煞", "食神"}, {"财用煞印", "印"},
                {"印绶用官", "正官"}, {"印用伤食", "食伤"}, {"印用七煞", "七煞"}, {"印绶遇财", "财"},
                {"食神生财", "财"}, {"食神带煞", "七煞"}, {"食用煞印", "印"}, {"食神带印透财", "财"},
                {"煞用食制", "食神"}, {"煞用印绶", "印"}, {"七煞用财", "财"},
                {"伤官用财", "财"}, {"伤官佩印", "印"}, {"伤官用煞印", "印"}, {"伤官带煞", "七煞"}, {"伤官用官", "正官"},
                {"阳刃用官", "正官"}, {"阳刃用煞", "七煞"},
                {"禄劫用官印护", "正官"}, {"禄劫用官财生", "正官"}, {"禄劫用财", "财"}, {"禄劫用伤食", "食伤"}};
        for (String[] r : rows) XIANG.put(r[0], r[1]);
    }

    static String xiangFor(String subtype) { return XIANG.get(subtype); }

    private final ChartModel m;
    UsefulGodEngine(ChartModel m) { this.m = m; }

    void computeBridge() {
        double best = -1;
        for (String a : GROUPS) {
            String b = controls(a);
            ChartModel.Group ga = m.grp(a), gb = m.grp(b);
            if (atLeast(ga.level, "STRONG") && atLeast(gb.level, "STRONG")) {
                double s = ga.share + gb.share;
                if (s > best) {
                    best = s;
                    m.conflictName = a + "与" + b;
                    m.bridgeGroup = generates(a);
                }
            }
        }
        if (m.bridgeGroup != null) {
            ChartModel.Group br = m.grp(m.bridgeGroup);
            m.bridge = br.present && atLeast(br.level, "MODERATE") ? "PRESENT" : "MISSING";
        }
        m.f.put("flow.bridge", m.bridge);
        m.f.put("flow.conflictName", m.conflictName);
        m.f.put("flow.bridgeName", m.bridgeGroup);
    }

    private void use(String god, String method) { m.useful = god; m.method = method; }

    void compute() {
        if (m.outer != null) {
            use(m.patternGod, m.transformE != null ? "化气" : "从势");
        } else if (m.urgent && m.grp(m.eGroup(m.needE)).present && m.elementRooted(m.needE)) {
            use(m.pickForElement(m.needE), "调候");
        } else if (m.bridge.equals("PRESENT") && wealthResolvesSealOutput()) {
            use(m.pick("财"), "扶抑");
        } else if (m.bridge.equals("PRESENT")) {
            use(m.pick(m.bridgeGroup), "通关");
        } else {
            String g = byPattern();
            if (g != null) use(g, "格局");
            else use(m.pick(fuyi()), "扶抑");
        }
        m.usefulGroup = group(m.useful);
        computeXiang();
        computeRoles();
        emit();
    }

    /** 印与食伤相持而财透，以财制印护食伤，不再机械取比劫通关。 */
    private boolean wealthResolvesSealOutput() {
        if (!"印与食伤".equals(m.conflictName)) return false;
        ChartModel.Group cai = m.grp("财");
        return cai.active || (m.strongBody() && cai.present);
    }

    private String byPattern() {
        if (m.mode.equals("SHUN")) {
            if (m.grp(group(m.patternGod)).level.equals("EXCESS") || m.strength.equals("VERY_WEAK")) return null;
            return m.patternGod;
        }
        String s = m.subtype;
        return switch (m.pattern) {
            case "七煞" -> switch (s) {
                case "煞用食制" -> m.god("食神").active ? "食神" : m.pick("食伤");
                case "煞用印绶" -> m.pick("印");
                default -> first("食伤", "印");
            };
            case "伤官" -> switch (s) {
                case "伤官佩印", "伤官用煞印" -> m.pick("印");
                case "伤官用财" -> m.pick("财");
                case "伤官兼用财印" -> m.weakBody() ? m.pick("印") : m.pick("财");
                default -> first("财", "印");
            };
            default -> switch (s) {
                case "阳刃用官", "禄劫用官印护", "禄劫用官财生" -> "正官";
                case "阳刃用煞", "禄劫用煞食制" -> "七煞";
                case "阳刃用财", "禄劫用财", "禄劫用财带伤食" -> m.pick("财");
                case "阳刃用食伤", "禄劫用伤食" -> m.pick("食伤");
                default -> first("官煞", "财", "食伤");
            };
        };
    }

    private String first(String... gs) {
        for (String g : gs) if (m.grp(g).active) return m.pick(g);
        for (String g : gs) if (m.grp(g).present) return m.pick(g);
        return null;
    }

    private String fuyi() {
        if (m.score >= 50) {
            if (m.grp("官煞").present && m.grp("印").count < 2) return "官煞";
            if (m.grp("食伤").present) return "食伤";
            return "财";
        }
        return atLeast(m.grp("官煞").level, "STRONG") || atLeast(m.grp("食伤").level, "STRONG") ? "印" : "比劫";
    }

    private void computeXiang() {
        String x = XIANG.get(m.subtype);
        if (x == null) return;
        String god = GROUPS.contains(x) ? m.pick(x) : x;
        if (!m.god(god).present) {
            // 煞用食制 may be carried by 伤官
            String alt = m.pick(group(god));
            if (m.god(alt).present && m.subtype.equals("煞用食制")) god = alt;
            else return;
        }
        if (god.equals(m.useful)) {
            god = null;
            String helper = generatedBy(m.usefulGroup), guard = controlledBy(controlledBy(m.usefulGroup));
            for (String g : List.of(helper, guard)) {
                for (int i : m.stemsOfGroup(g)) if (!m.rel.bound[i]) { god = m.ganGod[i]; break; }
                if (god != null) break;
            }
        }
        m.xiang = god;
    }

    private void computeRoles() {
        String fav = m.xiang != null ? group(m.xiang) : generatedBy(m.usefulGroup);
        Set<String> unfav = new HashSet<>();
        unfav.add(controlledBy(m.usefulGroup));
        if (m.outer != null) {
            unfav.addAll(LuckFit.forModel(m).badGroups());
        } else if (m.strongBody()) {
            unfav.add("比劫"); unfav.add("印");
        } else if (m.weakBody()) {
            for (String g : List.of("官煞", "食伤", "财")) if (atLeast(m.grp(g).level, "STRONG")) unfav.add(g);
        }
        for (ChartModel.Group g : m.groups.values()) {
            g.role = g.name.equals(m.usefulGroup) ? "USEFUL" : g.name.equals(fav) ? "FAVORABLE"
                    : unfav.contains(g.name) ? "UNFAVORABLE" : "IDLE";
        }
        for (ChartModel.God g : m.gods.values()) g.role = m.grp(group(g.name)).role;
        if (m.grp("官煞").mixed) {
            String chosen = null;
            for (String c : new String[]{m.useful, m.xiang, m.patternGod}) if (c != null && group(c).equals("官煞")) { chosen = c; break; }
            if (chosen != null) {
                String other = chosen.equals("正官") ? "七煞" : "正官";
                ChartModel.God c = m.god(chosen);
                if (!good(c.role)) c.role = "FAVORABLE";
                m.god(other).role = "UNFAVORABLE";
            }
        }
    }

    private void emit() {
        ChartFeatures f = m.f;
        for (ChartModel.God g : m.gods.values()) f.put("tenGods." + g.name + ".role", g.role);
        for (ChartModel.Group g : m.groups.values()) f.put("groups." + g.name + ".role", g.role);
        for (int i = 0; i < m.n; i++) {
            f.put("pillars." + POS[i] + "Zhi.role", m.role(m.zhiGod[i]));
            if (i != 2) f.put("pillars." + POS[i] + "Gan.role", m.role(m.ganGod[i]));
        }
        ChartModel.God u = m.god(m.useful);
        ChartModel.Group ug = m.grp(m.usefulGroup);
        String ue = m.godE(m.useful);
        f.put("usefulGod.tenGod", m.useful);
        f.put("usefulGod.group", m.usefulGroup);
        f.put("usefulGod.methodName", m.method);
        f.put("usefulGod.transparent", u.transparent);
        boolean strong = (ug.level.equals("MODERATE") || ug.level.equals("STRONG")) && ug.rooted && !u.combinedAway && !m.rootClashed(m.useful);
        f.put("usefulGod.strong", strong);
        String me = m.eOf(m.t.mainStem(m.zhi[1])), re = m.eOf(m.rulingStem);
        f.put("usefulGod.inSeason", me.equals(ue) || re.equals(ue) || BaziTables.generates(me, ue) || BaziTables.generates(re, ue));
        f.put("usefulGod.exposed", u.transparent && (m.xiang == null || ug.stemCount >= 2));

        f.put("xiangShen.present", m.xiang != null);
        f.put("xiangShen.tenGod", m.xiang);
        boolean xd = false;
        if (m.xiang != null) {
            ChartModel.Group k = m.grp(controlledBy(group(m.xiang)));
            xd = m.god(m.xiang).combinedAway || m.rootClashed(m.xiang) || (k.active && atLeast(k.level, "STRONG"));
        }
        f.put("xiangShen.damaged", xd);

        boolean over = false;
        for (ChartModel.Group g : m.groups.values()) {
            if (bad(g.role) && atLeast(g.level, "STRONG") && !m.grp(controlledBy(g.name)).active && !m.grp(generates(g.name)).active) over = true;
        }
        f.put("harmful.overwhelming", over);

        f.put("pattern.trueGod", (ue.equals(re) || ue.equals(me)) && u.transparent && !u.combinedAway);
        boolean inMonth = m.t.hidden(m.zhi[1]).stream().anyMatch(h -> m.eOf(h.gan()).equals(ue));
        f.put("pattern.falseGod", !inMonth && m.outer == null);

        boolean harmfulAway = m.gods.values().stream().anyMatch(g -> g.combinedAway && bad(g.role));
        f.put("rel.harmfulCombinedAway", harmfulAway);
        f.put("rel.usefulCombinedAway", u.combinedAway || (m.xiang != null && m.god(m.xiang).combinedAway));
        boolean hc = false;
        for (RelationAnalyzer.Pair p : m.rel.branchPairs) {
            if (!p.type().equals("CHONG") || p.resolved()) continue;
            String ra = m.role(m.zhiGod[p.a()]), rb = m.role(m.zhiGod[p.b()]);
            if ((bad(ra) && !good(rb)) || (bad(rb) && !good(ra))) hc = true;
        }
        f.put("rel.harmfulClashed", hc);
        f.put("rel.usefulClashed", m.rootClashed(m.useful) || (m.xiang != null && m.rootClashed(m.xiang)));
        f.put("rel.tombClashType", tombClashType());
    }

    private String tombClashType() {
        Set<Integer> tombs = new LinkedHashSet<>();
        for (RelationAnalyzer.Pair p : m.rel.branchPairs) {
            if (!p.type().equals("CHONG") || p.resolved()) continue;
            if (tomb(m.zhi[p.a()]) && tomb(m.zhi[p.b()])) { tombs.add(p.a()); tombs.add(p.b()); }
        }
        if (tombs.isEmpty()) return "NONE";
        boolean harmful = false, useful = false;
        List<Integer> uRoots = m.usefulRoots(m.useful);
        for (int idx : tombs) {
            if (idx == 1 && good(m.role(m.zhiGod[1]))) harmful = true;
            if (bad(m.role(m.zhiGod[idx]))) harmful = true;
            if (good(m.role(m.zhiGod[idx]))) useful = true;
            for (BaziTables.Hidden h : m.t.hidden(m.zhi[idx])) {
                String g = m.godOf(h.gan());
                String r = m.role(g);
                if (m.god(g).transparent && bad(r)) harmful = true;
                if (good(r)) useful = true;
            }
            if (m.god(m.useful).transparent && uRoots.size() == 1 && uRoots.contains(idx)) harmful = true;
        }
        if (harmful) return "HARMFUL_TOMB";
        return useful ? "USEFUL_TOMB" : "HARMFUL_TOMB";
    }
}
