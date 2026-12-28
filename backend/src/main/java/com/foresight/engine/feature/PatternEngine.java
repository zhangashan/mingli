package com.foresight.engine.feature;

import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.RelationAnalyzer;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** 格局、外格与子格 (§8). */
final class PatternEngine {
    private final ChartModel m;
    PatternEngine(ChartModel m) { this.m = m; }

    static String patternOf(String god) {
        return switch (god) {
            case "正官" -> "正官";
            case "七煞" -> "七煞";
            case "正财", "偏财" -> "财";
            case "正印", "偏印" -> "印";
            case "食神" -> "食神";
            case "伤官" -> "伤官";
            default -> "建禄月劫";
        };
    }

    void compute() {
        m.baseGod = m.zhiGod[1];
        m.zaqi = tomb(m.zhi[1]);
        if (outer()) {
            m.pattern = "外格";
            m.subtype = m.outerName;
            m.mode = null;
            m.patternGod = switch (m.outer) {
                case "专旺" -> "比肩";
                case "化气", "假化" -> m.pickForElement(m.transformE);
                default -> m.pick(m.followGroup);
            };
        } else {
            regular();
            m.mode = Set.of("正官", "财", "印", "食神").contains(m.pattern) ? "SHUN" : "NI";
            m.changed = !m.patternGod.equals(m.baseGod);
            if (!m.changed) m.changeReason = null;
            m.subtype = subtype();
        }
        ChartFeatures f = m.f;
        f.put("pattern.name", m.pattern);
        f.put("pattern.subtype", m.subtype);
        f.put("pattern.mode", m.mode);
        f.put("pattern.god", m.patternGod);
        f.put("pattern.baseGod", m.baseGod);
        f.put("pattern.changed", m.changed);
        f.put("pattern.changeReason", m.changeReason);
        f.put("pattern.isZaQi", m.zaqi);
        f.put("pattern.outer", m.outer);
        f.put("pattern.outerName", m.outerName);
        f.put("pattern.transformElementName", m.transformE == null ? null : ENAME.get(m.transformE));
        f.put("pattern.godDamaged", m.rel.has("CHONG", 1) || m.rel.has("XING", 1));
        f.put("pattern.godCombinedAway", m.god(m.patternGod).combinedAway);
        f.put("pattern.purity", purity());
        f.put("pattern.monthTransformedToYin", monthTransformedToYin());
        f.put("pattern.outerBrokenStem", outerBrokenStem());
    }

    private static String liuHeElement(String a, String b) {
        String s = a + b;
        if (s.equals("子丑") || s.equals("丑子")) return "EARTH";
        if (s.equals("寅亥") || s.equals("亥寅")) return "WOOD";
        if (s.equals("卯戌") || s.equals("戌卯")) return "FIRE";
        if (s.equals("辰酉") || s.equals("酉辰")) return "METAL";
        if (s.equals("巳申") || s.equals("申巳")) return "WATER";
        if (s.equals("午未") || s.equals("未午")) return "FIRE";
        return null;
    }

    private boolean monthTransformedToYin() {
        if (!"正官".equals(m.pattern) && !"阳刃".equals(m.pattern)) return false;
        String yinE = m.groupE("印");
        RelationAnalyzer.Frame fr = m.monthFrame();
        if (fr != null && yinE.equals(fr.element())) return true;
        for (RelationAnalyzer.Pair p : m.rel.branchPairs) {
            if (!p.type().equals("LIUHE") && !p.type().equals("LIUHE_FAR")) continue;
            if (p.a() != 1 && p.b() != 1) continue;
            if (yinE.equals(liuHeElement(m.zhi[p.a()], m.zhi[p.b()]))) return true;
        }
        Set<String> seen = new HashSet<>(Arrays.asList(m.zhi));
        for (List<String> grp : m.t.relations("SANHE")) {
            if (!grp.contains(m.zhi[1])) continue;
            String elem = m.t.element(grp.get(1));
            if (yinE.equals(elem) && seen.contains(grp.get(1)) && (seen.contains(grp.get(0)) || seen.contains(grp.get(2)))) {
                return true;
            }
        }
        return false;
    }

    private boolean outerBrokenStem() {
        if (m.outer == null) return false;
        for (int i : m.stems()) {
            if (m.rel.bound[i]) continue;
            String g = group(m.ganGod[i]);
            switch (m.outer) {
                case "化气", "假化" -> { if (m.transformE != null && BaziTables.controls(m.eOf(m.gan[i]), m.transformE)) return true; }
                case "专旺" -> { if ("官煞".equals(g)) return true; }
                case "从财" -> { if ("印".equals(g) || ("比劫".equals(g) && !m.grp("食伤").active)) return true; }
                case "从煞" -> { if ("食伤".equals(g) || "印".equals(g) || "比劫".equals(g)) return true; }
                case "从儿" -> { if ("印".equals(g) || "官煞".equals(g)) return true; }
                case "假从" -> {
                    if ("财".equals(m.followGroup) && ("印".equals(g) || ("比劫".equals(g) && !m.grp("食伤").active))) return true;
                    if ("官煞".equals(m.followGroup) && ("食伤".equals(g) || "印".equals(g) || "比劫".equals(g))) return true;
                }
                default -> {}
            }
        }
        return false;
    }

    /** The exposed stem representing a hidden stem: exact match first, then same element. */
    private String exposedAs(String hidden) {
        for (int i : m.stems()) if (m.gan[i].equals(hidden)) return hidden;
        String e = m.eOf(hidden);
        for (int i : m.stems()) if (m.eOf(m.gan[i]).equals(e)) return m.gan[i];
        return null;
    }

    private List<String> zaqiCandidates() {
        List<String> out = new ArrayList<>();
        List<BaziTables.Hidden> hs = m.t.hidden(m.zhi[1]);
        for (int k = 1; k < hs.size(); k++) {
            String h = hs.get(k).gan();
            if (group(m.godOf(h)).equals("比劫")) continue;
            String ex = exposedAs(h);
            if (ex != null && !out.contains(ex)) out.add(ex);
        }
        return out;
    }

    private void regular() {
        String base = m.baseGod;
        boolean baseExposed = exposedAs(m.t.mainStem(m.zhi[1])) != null;
        if (group(base).equals("比劫")) {
            if (m.zaqi && !baseExposed && !zaqiCandidates().isEmpty()) {
                chooseZaQi();
            } else {
                m.patternGod = base;
                m.pattern = yang(m.dm) && "帝旺".equals(m.t.stage(m.dm, m.zhi[1])) ? "阳刃" : "建禄月劫";
                return;
            }
        } else if (m.zaqi) {
            chooseZaQi();
        } else {
            m.patternGod = base;
        }
        RelationAnalyzer.Frame fr = m.monthFrame();
        if (fr != null && !fr.element().equals(m.godE(m.patternGod)) && !m.god(m.patternGod).transparent) {
            String g = m.eGroup(fr.element());
            if (!g.equals("比劫")) {
                String chosen = null;
                for (int i : m.stems()) if (m.eOf(m.gan[i]).equals(fr.element())) { chosen = m.ganGod[i]; break; }
                if (chosen == null) chosen = m.godOf(stemOf(fr.element(), yang(m.dm)));
                m.patternGod = chosen;
                m.changeReason = "会支";
            }
        }
        m.pattern = patternOf(m.patternGod);
    }

    private void chooseZaQi() {
        m.patternGod = m.baseGod;
        if (exposedAs(m.t.mainStem(m.zhi[1])) != null) return;
        List<String> c = zaqiCandidates();
        if (c.isEmpty()) return;
        RelationAnalyzer.Frame fr = m.monthFrame();
        List<String> order = List.of("官煞", "财", "印", "食伤");
        String best = c.stream().min(Comparator
                .comparingInt((String s) -> fr != null && m.eOf(s).equals(fr.element()) ? 0 : 1)
                .thenComparingInt(s -> m.eOf(s).equals(m.eOf(m.rulingStem)) ? 0 : 1)
                .thenComparingInt(s -> order.indexOf(group(m.godOf(s))))).orElseThrow();
        m.patternGod = m.godOf(best);
        m.changeReason = "透干";
    }

    private String purity() {
        List<String> seen = new ArrayList<>();
        for (BaziTables.Hidden h : m.t.hidden(m.zhi[1])) {
            String ex = exposedAs(h.gan());
            if (ex == null) continue;
            String g = m.godOf(ex);
            if (!group(g).equals("比劫") && !seen.contains(g)) seen.add(g);
        }
        if (seen.size() < 2) return "SINGLE";
        Set<String> gs = new HashSet<>();
        for (String g : seen) gs.add(group(g));
        boolean fight = (seen.contains("正官") && seen.contains("伤官"))
                || (gs.contains("财") && gs.contains("印"))
                || (seen.contains("食神") && seen.contains("偏印"))
                || (seen.contains("正官") && seen.contains("七煞"));
        if (fight) return "MIXED";
        boolean harmony = (gs.contains("官煞") && gs.contains("印"))
                || (gs.contains("财") && gs.contains("官煞"))
                || (gs.contains("食伤") && gs.contains("财"))
                || (gs.contains("食伤") && gs.contains("印"));
        return harmony ? "PURE" : "MIXED";
    }

    // ------------------------------------------------------------ §8.3
    /** 0 none, 1 residual only, 2 substantial root. */
    private int dayRoot() {
        int r = 0;
        for (int i = 0; i < m.n; i++) {
            for (BaziTables.Hidden h : m.t.hidden(m.zhi[i])) {
                if (!m.eOf(h.gan()).equals(m.dmE)) continue;
                r = Math.max(r, h.weight().equals("RESIDUAL") ? 1 : 2);
            }
        }
        return r;
    }

    private boolean inCommand(String e) {
        if (m.eOf(m.t.mainStem(m.zhi[1])).equals(e)) return true;
        RelationAnalyzer.Frame fr = m.monthFrame();
        return fr != null && fr.element().equals(e);
    }

    private boolean effectiveSupport(String follow) {
        // 印 in the branches as main qi also supports
        for (int i = 0; i < m.n; i++) if (group(m.zhiGod[i]).equals("印")) return true;
        int floatingSeal = 0;
        for (int i : m.stems()) {
            String g = group(m.ganGod[i]);
            if (!g.equals("比劫") && !g.equals("印")) continue;
            if (m.rel.bound[i] && inCommand(RelationAnalyzer.transformElement(m.gan[i]))) continue;
            boolean rooted = m.elementRooted(m.eOf(m.gan[i]));
            if (!rooted && group(m.zhiGod[i]).equals(follow)) continue;
            // 从财格而有印，如印无根，不碍相从：容忍一位虚浮无根之印
            if (!rooted && g.equals("印") && follow.equals("财") && m.strength.equals("VERY_WEAK") && ++floatingSeal == 1) continue;
            return true;
        }
        return false;
    }

    /** 从儿：食伤全局主导，日主无强根、无印比扶持，且财星足以引通。 */
    private boolean followsOutput(int root) {
        ChartModel.Group shi = m.grp("食伤"), cai = m.grp("财"), yin = m.grp("印"), bi = m.grp("比劫"), gs = m.grp("官煞");
        if (shi.share < 40 || !inCommand(m.groupE("食伤")) || yin.transparent || gs.transparent) return false;
        if (group(m.zhiGod[1]).equals("比劫")) return false;
        for (ChartModel.Group g : m.groups.values()) if (g.share > shi.share) return false;
        if (root > 1 || yin.present) return false;
        if (atLeast(bi.level, "MODERATE") || bi.stemCount > 1) return false;
        return cai.present && atLeast(cai.level, "MODERATE");
    }

    private boolean setOuter(String o) {
        m.outer = o;
        m.outerName = o;
        return true;
    }

    private boolean outer() {
        int root = dayRoot();
        int partner = m.rel.dayMasterPartner;
        if (partner >= 0) {
            String te = RelationAnalyzer.transformElement(m.dm);
            boolean cmd = inCommand(te);
            boolean killer = m.stems().stream().anyMatch(i -> BaziTables.controls(m.eOf(m.gan[i]), te));
            if (cmd && root <= 1 && !killer) { m.transformE = te; return setOuter("化气"); }
            if (m.sh(te) >= 35 && root <= 1 && (root == 1 || !cmd)) { m.transformE = te; return setOuter("假化"); }
        }
        ChartModel.Group gs = m.grp("官煞"), cai = m.grp("财"), shi = m.grp("食伤");
        int same = 0;
        for (int i = 0; i < m.n; i++) if (m.eOf(m.zhi[i]).equals(m.dmE)) same++;
        boolean frame = m.rel.formed().stream().anyMatch(fr -> fr.element().equals(m.dmE));
        if (m.sh(m.dmE) >= 55 && (frame || same >= 3) && (!gs.present || (gs.level.equals("WEAK") && !gs.transparent))) {
            setOuter("专旺");
            m.outerName = switch (m.dmE) { case "WOOD" -> "曲直"; case "FIRE" -> "炎上"; case "EARTH" -> "稼穑"; case "METAL" -> "从革"; default -> "润下"; };
            return true;
        }
        if (root == 0 && cai.share >= 45 && !effectiveSupport("财")) { m.followGroup = "财"; return setOuter("从财"); }
        if (root == 0 && gs.share >= 45 && !shi.transparent && !effectiveSupport("官煞")) { m.followGroup = "官煞"; return setOuter("从煞"); }
        if (followsOutput(root)) {
            m.followGroup = "食伤";
            return setOuter("从儿");
        }
        if (m.strength.equals("VERY_WEAK") && (cai.share >= 40 || gs.share >= 40) && weakSupport()) {
            m.followGroup = cai.share >= gs.share ? "财" : "官煞";
            return setOuter("假从");
        }
        return false;
    }

    private boolean weakSupport() {
        int strong = 0, weak = 0;
        for (int i = 0; i < m.n; i++) {
            for (BaziTables.Hidden h : m.t.hidden(m.zhi[i])) {
                String g = group(m.godOf(h.gan()));
                if (!g.equals("比劫") && !g.equals("印")) continue;
                if (h.weight().equals("RESIDUAL")) weak++; else strong++;
            }
        }
        for (int i : m.stems()) {
            String g = group(m.ganGod[i]);
            if ((g.equals("比劫") || g.equals("印")) && !m.elementRooted(m.eOf(m.gan[i]))) weak++;
        }
        return strong == 0 && weak == 1;
    }

    // ------------------------------------------------------------ §8.4
    private boolean a(String god) { return m.god(god).active; }
    private boolean ga(String g) { return m.grp(g).active; }

    private String subtype() {
        boolean sha = a("七煞"), guan = a("正官"), shi = a("食神"), shang = a("伤官");
        boolean cai = ga("财"), yin = ga("印"), out = ga("食伤"), mixed = m.grp("官煞").mixed;
        boolean caiP = m.grp("财").present;
        return switch (m.pattern) {
            case "正官" -> sha ? "官带煞" : shang && yin ? "官带伤用印" : cai && yin ? "官财印并用" : cai ? "官用财" : yin ? "官佩印" : "孤官";
            case "财" -> sha && yin ? "财用煞印" : sha || m.god("七煞").combinedAway ? "财带七煞" : shi && yin ? "财用食印"
                    : guan ? "财旺生官" : shang ? "财带伤官" : shi ? "财用食生" : yin ? "财格佩印" : "单用财";
            case "印" -> mixed ? "印官煞竞透" : sha && out ? "印用煞带伤食" : sha ? "印用七煞" : guan && out ? "印用官带伤食"
                    : guan ? "印绶用官" : cai ? "印绶遇财" : out ? "印用伤食" : "单用印";
            case "食神" -> sha && yin ? "食用煞印" : sha ? "食神带煞" : yin && cai ? "食神带印透财" : yin ? "食神带印" : cai ? "食神生财" : "单用食神";
            case "七煞" -> guan ? "煞带正官" : out && cai && yin ? "七煞用财" : out ? "煞用食制" : yin ? "煞用印绶" : cai ? "七煞用财"
                    : a("劫财") || (yang(m.dm) && "帝旺".equals(m.t.stage(m.dm, m.zhi[2]))) ? "煞用刃当" : "煞无制";
            case "伤官" -> guan ? "伤官用官" : sha && yin ? "伤官用煞印" : sha ? "伤官带煞" : cai && yin ? "伤官兼用财印"
                    : yin ? "伤官佩印" : cai ? "伤官用财" : "单用伤官";
            case "阳刃" -> mixed ? "阳刃官煞并出" : guan ? "阳刃用官" : sha ? "阳刃用煞" : caiP && out ? "阳刃用财" : out ? "阳刃用食伤" : "阳刃无制";
            default -> mixed ? "禄劫官煞并出" : guan && m.grp("印").present ? "禄劫用官印护" : guan ? "禄劫用官财生"
                    : sha && out ? "禄劫用煞食制" : caiP && out && (cai || atLeast(m.grp("财").level, "MODERATE")) ? "禄劫用财带伤食" : cai ? "禄劫用财" : out ? "禄劫用伤食" : "禄劫无用";
        };
    }
}
