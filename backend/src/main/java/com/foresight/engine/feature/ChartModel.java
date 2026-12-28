package com.foresight.engine.feature;

import com.foresight.config.BaziProperties;
import com.foresight.dto.Chart;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.RelationAnalyzer;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** Mutable working state for one chart while v2 features are computed. */
final class ChartModel {
    static final class God {
        final String name;
        int count, stemCount;
        boolean transparent, rooted, present, active, combinedAway, floating, damaged;
        double power, share;
        String level = "NONE", role = "IDLE";
        final List<String> positions = new ArrayList<>();
        God(String name) { this.name = name; }
    }

    static final class Group {
        final String name;
        int count, stemCount;
        boolean transparent, rooted, present, active, combinedAway, floating, mixed;
        double power, share;
        String level = "NONE", role = "IDLE";
        Group(String name) { this.name = name; }
    }

    final BaziTables t;
    final Chart chart;
    final ChartFeatures f = new ChartFeatures();
    final int n;
    final String dm, dmE;
    final String[] gan, zhi, ganGod, zhiGod;
    final RelationAnalyzer.Analysis rel;

    final double[] branchPower;
    final String[] branchFrame;
    final Map<String, Double> elem = new LinkedHashMap<>();
    final Map<String, Double> share = new LinkedHashMap<>();
    double elemTotal;
    final Map<String, God> gods = new LinkedHashMap<>();
    final Map<String, Group> groups = new LinkedHashMap<>();

    String season, rulingStem, rulingGroup, climate, moisture, needE;
    boolean urgent, satisfied;
    int score;
    String strength;

    String pattern, subtype, mode, patternGod, baseGod, changeReason, outer, outerName, transformE, followGroup;
    boolean zaqi, changed;
    String useful, usefulGroup, method, xiang;
    String status, breaker;
    String bridge = "NONE", bridgeGroup, conflictName;

    ChartModel(BaziTables t, Chart c) {
        this.t = t;
        this.chart = c;
        List<Chart.Pillar> ps = new ArrayList<>(List.of(c.pillars().year(), c.pillars().month(), c.pillars().day()));
        if (c.pillars().hour() != null) ps.add(c.pillars().hour());
        n = ps.size();
        dm = c.dayMaster();
        dmE = t.element(dm);
        gan = new String[n]; zhi = new String[n]; ganGod = new String[n]; zhiGod = new String[n];
        List<String> pos = new ArrayList<>(), gz = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Chart.Pillar p = ps.get(i);
            gan[i] = p.gan(); zhi[i] = p.zhi();
            ganGod[i] = i == 2 ? null : t.tenGod(dm, p.gan());
            zhiGod[i] = t.tenGod(dm, t.mainStem(p.zhi()));
            pos.add(POS[i]); gz.add(p.ganZhi());
        }
        rel = RelationAnalyzer.analyzeFull(t, pos, gz);
        branchPower = new double[n];
        branchFrame = new String[n];
        for (String g : BaziTables.TEN_GODS) gods.put(g, new God(g));
        for (String g : GROUPS) groups.put(g, new Group(g));
        for (String e : BaziTables.ELEMENTS) elem.put(e, 0.0);
    }

    boolean hasHour() { return n == 4; }
    God god(String g) { return gods.get(g); }
    Group grp(String g) { return groups.get(g); }
    String godOf(String stem) { return t.tenGod(dm, stem); }
    String eOf(String s) { return t.element(s); }
    String groupE(String g) { return groupElement(dmE, g); }
    String godE(String g) { return groupE(group(g)); }
    String eGroup(String e) { return elementGroup(dmE, e); }
    double sh(String e) { return share.get(e); }
    boolean strongBody() { return strength.equals("STRONG") || strength.equals("VERY_STRONG"); }
    boolean weakBody() { return strength.equals("WEAK") || strength.equals("VERY_WEAK"); }

    List<Integer> stems() {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (i != 2) l.add(i);
        return l;
    }

    List<Integer> stemsOfGroup(String g) { return stems().stream().filter(i -> group(ganGod[i]).equals(g)).toList(); }
    List<Integer> stemsOfGod(String g) { return stems().stream().filter(i -> ganGod[i].equals(g)).toList(); }

    boolean elementRooted(String e) {
        for (int i = 0; i < n; i++) for (BaziTables.Hidden h : t.hidden(zhi[i])) if (eOf(h.gan()).equals(e)) return true;
        return false;
    }

    /** Branches holding a root of element e. */
    List<Integer> rootBranches(String e) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < n; i++) for (BaziTables.Hidden h : t.hidden(zhi[i])) if (eOf(h.gan()).equals(e)) { l.add(i); break; }
        return l;
    }

    boolean mainBranchClashed(String god) {
        for (int i = 0; i < n; i++) if (zhiGod[i].equals(god) && rel.has("CHONG", i)) return true;
        return false;
    }

    boolean groupMainClashed(String g) {
        for (int i = 0; i < n; i++) if (group(zhiGod[i]).equals(g) && rel.has("CHONG", i)) return true;
        return false;
    }

    /** Root branch of a god is clashed: the branch whose main qi is that group, or any root when none is main. */
    boolean rootClashed(String god) {
        String g = group(god);
        boolean anyMain = false;
        for (int i = 0; i < n; i++) if (group(zhiGod[i]).equals(g)) anyMain = true;
        if (anyMain) return groupMainClashed(g);
        for (int i : rootBranches(groupE(g))) if (rel.has("CHONG", i)) return true;
        return false;
    }

    List<Integer> usefulRoots(String god) {
        String g = group(god);
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < n; i++) if (group(zhiGod[i]).equals(g)) l.add(i);
        return l.isEmpty() ? rootBranches(groupE(g)) : l;
    }

    RelationAnalyzer.Frame monthFrame() {
        for (RelationAnalyzer.Frame fr : rel.formed()) for (int m : fr.members()) if (m == 1) return fr;
        return null;
    }

    /** Representative ten god for a group: active stem first, then strongest, then same polarity as day master. */
    String pick(String g) {
        List<String> m = BaziTables.GROUPS.get(g);
        God a = god(m.get(0)), b = god(m.get(1));
        if (a.active != b.active) return a.active ? a.name : b.name;
        if (a.transparent != b.transparent) return a.transparent ? a.name : b.name;
        if (a.power != b.power) return a.power > b.power ? a.name : b.name;
        return m.get(0);
    }

    String pickForElement(String e) { return pick(eGroup(e)); }

    String role(String god) { return god(god).role; }
    String gRole(String g) { return grp(g).role; }

    // ------------------------------------------------------------------ §5
    void computePower() {
        double[] w = {1.0, 3.0, 1.5, 1.0};
        for (RelationAnalyzer.Frame fr : rel.formed()) for (int m : fr.members()) if (branchFrame[m] == null) branchFrame[m] = fr.element();
        elem.merge(dmE, 1.0, Double::sum);
        for (int i = 0; i < n; i++) {
            if (i != 2) {
                double p = rel.bound[i] ? 0.3 : 1.0;
                elem.merge(eOf(gan[i]), p, Double::sum);
                god(ganGod[i]).power += p;
            }
            double bp = w[i] * (rel.has("CHONG", i) ? 0.7 : 1.0);
            if (branchFrame[i] != null) {
                bp *= 1.2;
                branchPower[i] = bp;
                elem.merge(branchFrame[i], bp, Double::sum);
                god(godOf(stemOf(branchFrame[i], yang(t.mainStem(zhi[i]))))).power += bp;
            } else {
                branchPower[i] = bp;
                List<BaziTables.Hidden> hs = t.hidden(zhi[i]);
                for (int k = 0; k < hs.size(); k++) {
                    double p = bp * hiddenShare(hs.size(), k);
                    elem.merge(eOf(hs.get(k).gan()), p, Double::sum);
                    god(godOf(hs.get(k).gan())).power += p;
                }
            }
        }
        elemTotal = elem.values().stream().mapToDouble(Double::doubleValue).sum();
        for (String e : BaziTables.ELEMENTS) share.put(e, elem.get(e) / elemTotal * 100);

        for (int i = 0; i < n; i++) {
            if (i != 2) {
                God g = god(ganGod[i]);
                g.count++; g.stemCount++; g.transparent = true; g.present = true;
                if (!rel.bound[i]) g.active = true;
                g.positions.add(POS[i] + "Gan");
            }
            for (BaziTables.Hidden h : t.hidden(zhi[i])) {
                God g = god(godOf(h.gan()));
                g.rooted = true;
                if (h.weight().equals("MAIN")) { g.count++; g.present = true; g.positions.add(POS[i] + "Zhi"); }
                else g.positions.add(POS[i] + "Hidden" + h.gan());
            }
        }
        double total = gods.values().stream().mapToDouble(g -> g.power).sum();
        for (God g : gods.values()) {
            g.share = total == 0 ? 0 : g.power / total * 100;
            g.combinedAway = g.transparent && !g.active;
            g.floating = g.transparent && !elementRooted(godE(g.name));
            g.level = g.present ? level(g.share, 0.6) : "NONE";
        }
        for (Group gr : groups.values()) {
            List<String> m = BaziTables.GROUPS.get(gr.name);
            God a = god(m.get(0)), b = god(m.get(1));
            gr.count = a.count + b.count;
            gr.stemCount = a.stemCount + b.stemCount;
            gr.transparent = a.transparent || b.transparent;
            gr.rooted = a.rooted || b.rooted;
            gr.present = a.present || b.present;
            gr.active = a.active || b.active;
            gr.combinedAway = gr.transparent && !gr.active;
            gr.floating = gr.transparent && !elementRooted(groupE(gr.name));
            gr.mixed = a.active && b.active;
            gr.power = a.power + b.power;
            gr.share = a.share + b.share;
            gr.level = gr.present ? level(gr.share, 1.0) : "NONE";
        }
        for (God g : gods.values()) {
            Group killer = grp(controlledBy(group(g.name)));
            g.damaged = g.present && (g.combinedAway || mainBranchClashed(g.name)
                    || (killer.active && atLeast(killer.level, "STRONG") && lv(g.level) <= lv("MODERATE")));
        }
    }

    static double hiddenShare(int size, int k) {
        if (size == 1) return 1.0;
        if (size == 2) return k == 0 ? 0.7 : 0.3;
        return k == 0 ? 0.6 : k == 1 ? 0.3 : 0.1;
    }

    boolean groupDamaged(String g) {
        Group gr = grp(g);
        Group killer = grp(controlledBy(g));
        return gr.present && (gr.combinedAway || groupMainClashed(g) || (killer.active && atLeast(killer.level, "STRONG")));
    }

    double branchSupport(int i) {
        if (branchFrame[i] != null) {
            String g = eGroup(branchFrame[i]);
            return g.equals("比劫") || g.equals("印") ? 1 : 0;
        }
        List<BaziTables.Hidden> hs = t.hidden(zhi[i]);
        double s = 0;
        for (int k = 0; k < hs.size(); k++) {
            String g = group(godOf(hs.get(k).gan()));
            if (g.equals("比劫") || g.equals("印")) s += hiddenShare(hs.size(), k);
        }
        String main = group(zhiGod[i]);
        // A branch whose main qi supports the day master is predominantly supportive.
        if (main.equals("比劫") || main.equals("印")) s = Math.max(s, 0.85);
        return s;
    }

    boolean hasLuRoot() {
        for (int i = 0; i < n; i++) {
            String st = t.stage(dm, zhi[i]);
            if (st.equals("临官") || st.equals("长生") || (st.equals("帝旺") && yang(dm))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ §6
    void computeStrength(BaziProperties.Strength cfg) {
        double month = branchSupport(1);
        double rootSum = 0, rootW = 0;
        for (int i : new int[]{0, 2, 3}) if (i < n) { rootSum += branchSupport(i) * branchPower[i]; rootW += branchPower[i]; }
        double root = rootSum / rootW;
        if (hasLuRoot()) root = Math.min(1, root + 0.2);
        else if (!elementRooted(dmE)) root = Math.max(0, root - 0.15);
        double stem = 0;
        for (int i : stems()) {
            String g = group(ganGod[i]);
            if (!rel.bound[i] && (g.equals("比劫") || g.equals("印"))) stem += 1;
        }
        stem /= stems().size();
        double totalW = cfg.monthWeight() + cfg.rootWeight() + cfg.stemWeight();
        score = (int) Math.round(100 * (month * cfg.monthWeight() + root * cfg.rootWeight() + stem * cfg.stemWeight()) / totalW);
        strength = score >= cfg.veryStrong() ? "VERY_STRONG" : score >= cfg.strong() ? "STRONG"
                : score > cfg.weak() ? "BALANCED" : score > cfg.veryWeak() ? "WEAK" : "VERY_WEAK";
        f.put("strength.score", score);
        f.put("strength.level", strength);
        f.put("strength.month", Math.round(month * cfg.monthWeight()));
        f.put("strength.root", Math.round(root * cfg.rootWeight()));
        f.put("strength.stem", Math.round(stem * cfg.stemWeight()));
        String mg = group(zhiGod[1]);
        f.put("strength.inSeason", mg.equals("比劫") || mg.equals("印") || rulingGroup.equals("比劫") || rulingGroup.equals("印"));
        boolean hasStrongNonTomb = false, hasTombRoot = false;
        for (int i = 0; i < n; i++) {
            boolean dmInBranch = false, strongHidden = false;
            for (BaziTables.Hidden h : t.hidden(zhi[i])) {
                if (eOf(h.gan()).equals(dmE)) {
                    dmInBranch = true;
                    if (!h.weight().equals("RESIDUAL")) strongHidden = true;
                }
            }
            if (!dmInBranch) continue;
            if (tomb(zhi[i])) hasTombRoot = true;
            else if (strongHidden || Set.of("长生", "临官", "帝旺").contains(t.stage(dm, zhi[i]))) hasStrongNonTomb = true;
        }
        f.put("strength.rootedInTomb", !hasStrongNonTomb && hasTombRoot);
    }

    // ------------------------------------------------------------------ §7
    private static final Map<String, String[][]> SEASONAL = Map.of(
            "WOOD", new String[][]{{"FIRE", "METAL"}, {"WATER", "FIRE"}, {"WATER", "EARTH"}, {"FIRE", "WATER"}},
            "FIRE", new String[][]{{"WOOD", "WATER"}, {"WATER", "WOOD"}, {"WOOD", "WATER"}, {"WOOD", "WATER"}},
            "EARTH", new String[][]{{"FIRE", "WOOD"}, {"WATER", "FIRE"}, {"FIRE", "METAL"}, {"FIRE", "WATER"}},
            "METAL", new String[][]{{"EARTH", "WATER"}, {"WATER", "WOOD"}, {"FIRE", "EARTH"}, {"FIRE", "WATER"}},
            "WATER", new String[][]{{"EARTH", "WATER"}, {"METAL", "FIRE"}, {"METAL", "EARTH"}, {"FIRE", "METAL"}});

    void computeClimate(int seasonIdx) {
        double fire = sh("FIRE"), water = sh("WATER");
        climate = switch (season) {
            case "WINTER" -> "COLD";
            case "SUMMER" -> "HOT";
            default -> fire >= 35 && water < 10 ? "HOT" : water >= 35 && fire < 10 ? "COLD" : "NEUTRAL";
        };
        double dry = fire, wet = water;
        for (int i = 0; i < n; i++) {
            double s = branchPower[i] / elemTotal * 100;
            if (zhi[i].equals("未") || zhi[i].equals("戌")) dry += s;
            if (zhi[i].equals("辰") || zhi[i].equals("丑")) wet += s;
        }
        moisture = dry >= 40 && wet < 15 ? "DRY" : wet >= 40 && dry < 15 ? "WET" : "BALANCED";
        urgent = !climate.equals("NEUTRAL") || !moisture.equals("BALANCED");
        if (climate.equals("COLD")) needE = "FIRE";
        else if (climate.equals("HOT")) needE = "WATER";
        else if (moisture.equals("WET")) needE = "FIRE";
        else if (moisture.equals("DRY")) needE = "WATER";
        satisfied = true;
        if (urgent) {
            boolean exposed = false;
            for (int i = 0; i < n; i++) if (eOf(gan[i]).equals(needE)) exposed = true;
            satisfied = (exposed && elementRooted(needE)) || sh(needE) >= 12;
        }
        String[] fit = SEASONAL.get(dmE)[seasonIdx];
        double good = sh(fit[0]), badv = sh(fit[1]);
        f.put("climate", climate);
        f.put("climateInfo.moisture", moisture);
        f.put("climateInfo.urgent", urgent);
        f.put("climateInfo.satisfied", satisfied);
        f.put("climateInfo.needElementName", needE == null ? null : ENAME.get(needE));
        f.put("climateInfo.seasonalFit", good >= 12 && badv < 25 ? "GOOD" : badv >= 30 && good < 10 ? "BAD" : "NEUTRAL");
    }

    /** 显著出现：透干、为某支本气，或力量占比 ≥ 8%；仅藏于中余气的微量五行不算。 */
    boolean significant(String e) {
        if (sh(e) >= 8) return true;
        for (int i = 0; i < n; i++) if (eOf(gan[i]).equals(e) || eOf(t.mainStem(zhi[i])).equals(e)) return true;
        return false;
    }

    void emitBase() {
        f.relations(rel.relations);
        f.put("relations", rel.relations);
        boolean yearClashesMonth = rel.branchPairs.stream().anyMatch(p -> p.type().equals("CHONG")
                && Math.min(p.a(), p.b()) == 0 && Math.max(p.a(), p.b()) == 1);
        f.put("relations.yearClashesMonth", yearClashesMonth);
        f.put("gender", chart.gender().name());
        f.put("dayMaster", dm);
        f.put("dayMasterElement", dmE);
        f.put("dayMasterPolarity", yang(dm) ? "YANG" : "YIN");
        f.put("hasHourPillar", hasHour());
        f.put("month.zhi", zhi[1]);
        f.put("month.season", season);
        f.put("month.seasonName", switch (season) { case "SPRING" -> "春"; case "SUMMER" -> "夏"; case "AUTUMN" -> "秋"; default -> "冬"; });
        f.put("month.rulingStem", rulingStem);
        f.put("month.rulingGroup", rulingGroup);

        String dom = null, weak = null;
        int missing = 0;
        for (String e : BaziTables.ELEMENTS) {
            double s = sh(e);
            f.put("elements." + e + ".share", round(s));
            f.put("elements." + e + ".present", s > 0);
            f.put("elements." + e + ".significant", significant(e));
            if (s <= 0) missing++;
            if (dom == null || s > sh(dom)) dom = e;
            if (s > 0 && (weak == null || s < sh(weak))) weak = e;
        }
        f.put("elements.dominant", dom);
        f.put("elements.dominantName", ENAME.get(dom));
        f.put("elements.weakestName", ENAME.get(weak));
        f.put("elements.balance", sh(dom) >= 45 || missing >= 2 ? "EXTREME" : sh(dom) <= 32 && missing == 0 ? "BALANCED" : "UNEVEN");
        String mother = eShift(dmE, -1);
        boolean over = sh(mother) >= 40 && sh(dmE) < 20;
        f.put("elements.overGeneration", over);
        f.put("elements.overGenerationName", !over ? null : switch (mother) {
            case "EARTH" -> "土多金埋"; case "FIRE" -> "火多土焦"; case "WOOD" -> "木多火炽"; case "WATER" -> "水多木漂"; default -> "金多水浊";
        });

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < n; i++) { seen.add(gan[i]); for (BaziTables.Hidden h : t.hidden(zhi[i])) seen.add(h.gan()); }
        for (String s : BaziTables.GAN) f.put("stems." + s + ".present", seen.contains(s));
        Set<String> seenZhi = new HashSet<>(Arrays.asList(zhi));
        for (String z : BaziTables.ZHI) f.put("branches." + z + ".present", seenZhi.contains(z));

        God top = null;
        for (God g : gods.values()) {
            String k = "tenGods." + g.name + ".";
            f.put(k + "count", g.count);
            f.put(k + "stemCount", g.stemCount);
            f.put(k + "transparent", g.transparent);
            f.put(k + "rooted", g.rooted);
            f.put(k + "positions", List.copyOf(g.positions));
            f.put(k + "present", g.present);
            f.put(k + "active", g.active);
            f.put(k + "combinedAway", g.combinedAway);
            f.put(k + "floating", g.floating);
            f.put(k + "level", g.level);
            f.put(k + "damaged", g.damaged);
            if (top == null || g.power > top.power) top = g;
        }
        f.put("tenGods.dominant", top.name);
        for (Group g : groups.values()) {
            String k = "groups." + g.name + ".";
            f.put(k + "count", g.count);
            f.put(k + "stemCount", g.stemCount);
            f.put(k + "transparent", g.transparent);
            f.put(k + "rooted", g.rooted);
            f.put(k + "present", g.present);
            f.put(k + "active", g.active);
            f.put(k + "combinedAway", g.combinedAway);
            f.put(k + "floating", g.floating);
            f.put(k + "mixed", g.mixed);
            f.put(k + "level", g.level);
        }

        for (int i = 0; i < 4; i++) {
            String zk = "pillars." + POS[i] + "Zhi.", gk = "pillars." + POS[i] + "Gan.";
            if (i >= n) {
                for (String k : List.of(zk, gk)) {
                    f.put(k + "mainTenGod", null); f.put(k + "group", null); f.put(k + "role", null);
                    f.put(k + "clashed", false); f.put(k + "punished", false);
                }
                continue;
            }
            if (i == 2) f.put(zk + "zhi", zhi[2]);
            f.put(zk + "mainTenGod", zhiGod[i]);
            f.put(zk + "group", group(zhiGod[i]));
            f.put(zk + "clashed", rel.has("CHONG", i));
            f.put(zk + "punished", rel.has("XING", i));
            if (i != 2) {
                f.put(gk + "mainTenGod", ganGod[i]);
                f.put(gk + "group", group(ganGod[i]));
                f.put(gk + "clashed", false);
                f.put(gk + "punished", false);
            }
        }

        int chong = 0, combine = rel.stemCombines.size() + rel.formed().size();
        Set<Integer> war = new HashSet<>();
        int xing = 0;
        boolean monthResolved = false, monthClash = false;
        for (RelationAnalyzer.Pair p : rel.branchPairs) {
            boolean month = p.a() == 1 || p.b() == 1;
            switch (p.type()) {
                case "LIUHE" -> combine++;
                case "CHONG" -> {
                    if (month) monthClash = true;
                    if (!p.resolved()) { chong++; war.add(p.a()); war.add(p.b()); }
                    else if (month) monthResolved = true;
                }
                case "XING" -> {
                    if (!p.resolved()) { xing++; war.add(p.a()); war.add(p.b()); }
                    else if (month) monthResolved = true;
                }
                default -> {}
            }
        }
        f.put("rel.chongCount", chong);
        f.put("rel.combineCount", combine);
        f.put("rel.earthWar", chong >= 2 || (chong == 1 && xing >= 1 && war.size() >= 3));
        f.put("rel.monthClashResolved", monthResolved);
        f.put("rel.monthTombClash", tomb(zhi[1]) && monthClash);
        f.put("rel.dayMasterCombined", rel.dayMasterPartner >= 0);
        f.put("rel.dayMasterCombineGod", rel.dayMasterPartner >= 0 ? ganGod[rel.dayMasterPartner] : null);

        List<String> sanHeElems = new ArrayList<>();
        for (List<String> group : t.relations("SANHE")) {
            String a = group.get(0), mid = group.get(1), c = group.get(2);
            if (seenZhi.contains(mid) && (seenZhi.contains(a) || seenZhi.contains(c))) {
                String e = t.element(mid);
                if (!sanHeElems.contains(e)) sanHeElems.add(e);
            }
        }
        f.put("rel.sanHeElements", List.copyOf(sanHeElems));
        f.put("rel.stemCombineStatus", stemCombineStatus());
        f.put("rel.clashResolvedByCombine", rel.branchPairs.stream().anyMatch(p -> p.type().equals("CHONG") && p.resolved()));
        f.put("rel.combineTriggersClash", combineTriggersClash());
        f.put("rel.birthBranchClashed", rel.branchPairs.stream().anyMatch(p -> p.type().equals("CHONG") && !p.resolved() && "寅申巳亥".contains(zhi[p.a()])));
        f.put("rel.peachBranchClashed", rel.branchPairs.stream().anyMatch(p -> p.type().equals("CHONG") && !p.resolved() && cardinal(zhi[p.a()])));
        f.put("rel.clashDominance", clashDominance());
    }

    private String stemCombineStatus() {
        for (int k = 1; k + 1 < n; k++) {
            if (t.paired("HE", gan[k - 1], gan[k]) && t.paired("HE", gan[k], gan[k + 1])) return "JEALOUS";
        }
        for (int a = 0; a < n; a++) {
            for (int b = a + 2; b < n; b++) {
                if (!t.paired("HE", gan[a], gan[b])) continue;
                String ea = eOf(gan[a]), eb = eOf(gan[b]);
                for (int mid = a + 1; mid < b; mid++) {
                    String em = eOf(gan[mid]);
                    if (BaziTables.controls(em, ea) || BaziTables.controls(em, eb)) return "BLOCKED";
                }
            }
        }
        if (n == 4 && t.paired("HE", gan[0], gan[3])) return "FAR";
        for (int i = 0; i + 1 < n; i++) if (t.paired("HE", gan[i], gan[i + 1])) return "NORMAL";
        return "NONE";
    }

    private boolean sameSanHe(String a, String b) {
        if (a.equals(b)) return false;
        for (List<String> grp : t.relations("SANHE")) if (grp.contains(a) && grp.contains(b)) return true;
        return false;
    }

    private boolean combineTriggersClash() {
        if (n < 4) return false;
        for (int i = 0; i < n; i++) {
            String z = zhi[i];
            int cnt = 0;
            for (String b : zhi) if (b.equals(z)) cnt++;
            if (cnt != 2) continue;
            String opp = null, fourth = null;
            for (String b : zhi) {
                if (b.equals(z)) continue;
                if (t.paired("CHONG", z, b)) opp = b;
                else fourth = b;
            }
            if (opp != null && fourth != null && (t.paired("LIUHE", z, fourth) || sameSanHe(z, fourth))) return true;
        }
        return false;
    }

    private String clashDominance() {
        boolean any = false, weakClashesStrong = false, strongClashesWeak = false;
        for (RelationAnalyzer.Pair p : rel.branchPairs) {
            if (!p.type().equals("CHONG") || p.resolved()) continue;
            any = true;
            double sa = sh(eOf(zhi[p.a()])), sb = sh(eOf(zhi[p.b()]));
            double diff = Math.abs(sa - sb);
            if (diff >= 12.0) {
                int strongIdx = sa > sb ? p.a() : p.b();
                int weakIdx = sa > sb ? p.b() : p.a();
                if ((strongIdx == 1 || strongIdx == 2) && weakIdx > strongIdx) weakClashesStrong = true;
                else strongClashesWeak = true;
            }
        }
        if (!any) return "NONE";
        if (weakClashesStrong) return "WEAK_CLASHES_STRONG";
        if (strongClashesWeak) return "STRONG_CLASHES_WEAK";
        return "BALANCED";
    }
}
