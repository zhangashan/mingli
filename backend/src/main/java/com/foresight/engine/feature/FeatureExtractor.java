package com.foresight.engine.feature;

import com.foresight.config.BaziProperties;
import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Gender;
import com.foresight.dto.Chart;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.RelationAnalyzer;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleLoader;
import com.foresight.engine.rule.RuleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** Feature engine v2 (docs/phase2/feature-engine-v2-spec.md). */
@Component
public class FeatureExtractor {
    private final BaziTables t;
    private final BaziProperties.Strength cfg;
    private final PatternStatus status;

    @Autowired
    public FeatureExtractor(BaziTables t, BaziProperties props, RuleRepository rules) {
        this(t, props, rules.get().rules());
    }

    public FeatureExtractor(BaziTables t, BaziProperties props) {
        this(t, props, new RuleLoader("classpath:rules/", true, false).load().rules());
    }

    public FeatureExtractor(BaziTables t, BaziProperties props, List<Rule> rules) {
        this.t = t;
        this.cfg = props.strength();
        this.status = new PatternStatus(rules);
    }

    public List<Chart.RelationInfo> relations(Chart c) {
        return new ChartModel(t, c).rel.relations;
    }

    public Chart.Features summary(Chart c) {
        ChartFeatures f = extract(c);
        List<String> fav = new ArrayList<>(), unfav = new ArrayList<>();
        for (String g : BaziTables.GROUPS.keySet()) {
            String r = f.str("groups." + g + ".role");
            if ("FAVORABLE".equals(r)) fav.add(g);
            if ("UNFAVORABLE".equals(r)) unfav.add(g);
        }
        return new Chart.Features(f.str("strength.level"), (Integer) f.get("strength.score"), f.str("pattern.name"),
                f.str("usefulGod.tenGod"), fav, unfav, f.relations());
    }

    public ChartFeatures extract(Chart c) {
        return model(c).f.withSanming(t, c);
    }

    private ChartModel model(Chart c) {
        ChartModel m = new ChartModel(t, c);
        int si = Math.floorMod(BaziTables.zhiIndex(m.zhi[1]) - 2, 12) / 3;
        m.season = List.of("SPRING", "SUMMER", "AUTUMN", "WINTER").get(si);
        m.rulingStem = c.monthCommand() != null && c.monthCommand().rulingStem() != null ? c.monthCommand().rulingStem() : t.mainStem(m.zhi[1]);
        m.rulingGroup = group(m.godOf(m.rulingStem));
        m.computePower();
        m.emitBase();
        m.computeStrength(cfg);
        m.computeClimate(si);
        new PatternEngine(m).compute();
        UsefulGodEngine ug = new UsefulGodEngine(m);
        ug.computeBridge();
        ug.compute();
        LayoutEngine layout = new LayoutEngine(m);
        layout.positional();
        status(m);
        layout.rest();
        child(m, m.f, ChildrenSchool.ZHENQUAN_GUANSHA);
        overview(m);
        return m;
    }

    private void status(ChartModel m) {
        ChartFeatures f = m.f;
        PatternStatus.Result r = status.evaluate(f, m.outer);
        m.status = r.status();
        m.breaker = r.breakerRule() == null ? null : PatternStatus.breaker(m, r.breakerRule());
        f.put("pattern.status", m.status);
        f.put("pattern.breaker", m.breaker);
        f.put("pattern.auspiciousBreaks", m.breaker != null && Set.of("正财", "偏财", "正官", "正印", "食神").contains(m.breaker));
        boolean ok = m.status.equals("SUCCESS") || m.status.equals("FAILURE_WITH_RESCUE");
        f.put("pattern.inauspiciousHelps", ok && m.xiang != null && Set.of("七煞", "伤官", "偏印", "劫财").contains(m.xiang));

        boolean strong = f.bool("usefulGod.strong");
        boolean xiangOk = !f.bool("xiangShen.damaged");
        f.put("pattern.grade", m.status.equals("SUCCESS") && strong && xiangOk ? "HIGH"
                : m.status.equals("FAILURE") || !strong ? "LOW" : "MID");
        f.put("pattern.changeEffect", !m.changed ? "NEUTRAL" : ok ? "GOOD" : m.status.equals("FAILURE") ? "BAD" : "NEUTRAL");

        boolean frameGood = false, frameBad = false;
        for (RelationAnalyzer.Frame fr : m.rel.formed()) {
            String role = m.gRole(m.eGroup(fr.element()));
            if (good(role)) frameGood = true;
            if (bad(role)) frameBad = true;
        }
        boolean rescueLost = m.xiang != null && m.god(m.xiang).combinedAway;
        f.put("pattern.reversal", rescueLost || frameBad ? "SUCCESS_TO_FAILURE"
                : f.bool("rel.harmfulCombinedAway") || frameGood ? "FAILURE_TO_SUCCESS" : "NONE");

        boolean temper = yang(m.dm) ? m.strongBody() && (m.grp("食伤").active || m.god("正官").active)
                : m.weakBody() && (m.grp("印").active || m.grp("比劫").active);
        f.put("usefulGod.balancedTemper", temper && m.status.equals("SUCCESS"));
    }

    public void applyChildrenSchool(Chart c, ChartFeatures f, ChildrenSchool school) {
        if (school.name().equals(f.str("childrenSchool"))) return;
        child(model(c), f, school);
    }

    private void child(ChartModel m, ChartFeatures f, ChildrenSchool school) {
        f.put("childrenSchool", school.name());
        ChartModel.Group gs = m.grp("官煞"), shi = m.grp("食伤"), yin = m.grp("印"), bi = m.grp("比劫"), cai = m.grp("财");
        String g;
        if (m.chart.gender() == Gender.MALE) {
            g = school == ChildrenSchool.DITIAN_SHISHANG ? "食伤" : gs.present ? "官煞" : "财";
        } else if (shi.level.equals("EXCESS") && yin.present) g = "印";
        else if (shi.level.equals("WEAK") && bi.present) g = "比劫";
        else if (atLeast(yin.level, "STRONG") && !shi.present) g = "财";
        else if (atLeast(cai.level, "STRONG") && shi.present && cai.share > shi.share) g = "比劫";
        else g = "食伤";
        ChartModel.Group cg = m.grp(g);
        ChartModel.Group killer = m.grp(controlledBy(g));
        boolean damaged = cg.combinedAway || m.groupMainClashed(g) || (killer.active && atLeast(killer.level, "STRONG"));
        f.put("kin.child.group", g);
        f.put("kin.child.damaged", damaged);
        f.put("kin.child.state", LayoutEngine.kinState(cg, damaged));
        String stage = null;
        if (m.hasHour()) {
            String st = t.stage(stemOf(m.groupE(g), yang(m.dm)), m.zhi[3]);
            stage = switch (st) {
                case "长生", "冠带", "临官", "帝旺" -> "WANG";
                case "死", "墓", "绝" -> "JUE";
                default -> "MID";
            };
        }
        f.put("kin.childStage", stage);
    }

    private void overview(ChartModel m) {
        List<Chart.Decade> ds = m.chart.luck() == null || m.chart.luck().decades() == null ? List.of() : m.chart.luck().decades();
        LuckFit fit = LuckFit.forModel(m);
        int goodN = 0, badN = 0;
        for (Chart.Decade d : ds.subList(0, Math.min(6, ds.size()))) {
            String r = fit.fit(m.godOf(d.ganZhi().substring(0, 1)), m.godOf(t.mainStem(d.ganZhi().substring(1))));
            if (r.equals("GOOD")) goodN++;
            if (r.equals("BAD")) badN++;
        }
        m.f.put("luckOverview.quality", goodN >= 4 ? "GOOD" : badN >= 4 ? "POOR" : "MIXED");
    }

    private void luck(ChartModel m, ChartFeatures f, String gz, String prev) {
        String lg = gz.substring(0, 1), lz = gz.substring(1);
        String lgt = m.godOf(lg), lzt = m.godOf(t.mainStem(lz));
        String lgr = m.role(lgt), lzr = m.role(lzt);
        boolean supports = good(lzr) || (good(lgr) && !bad(lzr));
        boolean harms = bad(lzr) && !good(lgr);
        f.put("luck.ganZhi", gz);
        f.put("luck.ganTenGod", lgt);
        f.put("luck.zhiMainTenGod", lzt);
        f.put("luck.ganRole", lgr);
        f.put("luck.zhiRole", lzr);
        f.put("luck.supportsUseful", supports);
        f.put("luck.harmsUseful", harms);

        boolean awayU = false, awayH = false;
        for (int i : m.stems()) if (t.paired("HE", lg, m.gan[i])) {
            if (good(m.role(m.ganGod[i]))) awayU = true;
            if (bad(m.role(m.ganGod[i]))) awayH = true;
        }
        f.put("luck.combinesAwayUseful", awayU);
        f.put("luck.combinesAwayHarmful", awayH);
        f.put("luck.falseGood", supports && (awayU || (m.pattern.equals("正官") && (lgt.equals("七煞") || lzt.equals("七煞")))));
        String lzg = group(lzt);
        boolean falseBad = false;
        if (harms) {
            for (String g : List.of(controlledBy(lzg), generates(lzg))) {
                ChartModel.Group x = m.grp(g);
                if (x.active && good(x.role)) falseBad = true;
            }
        }
        f.put("luck.falseBad", falseBad);
        f.put("luck.clashesMonth", t.paired("CHONG", lz, m.zhi[1]));
        boolean cu = false;
        for (String g : new String[]{m.useful, m.xiang}) {
            if (g == null) continue;
            for (int i : m.usefulRoots(g)) if (t.paired("CHONG", lz, m.zhi[i])) cu = true;
        }
        f.put("luck.clashesUseful", cu);

        String want = UsefulGodEngine.xiangFor(m.subtype);
        boolean completes = false;
        if (m.status.equals("UNDETERMINED") || m.status.equals("SUCCESS_WITH_FLAW")) {
            if (want != null) {
                String wg = GROUPS.contains(want) ? want : group(want);
                completes = !m.grp(wg).active && (group(lgt).equals(wg) || lzg.equals(wg));
            } else if (m.outer == null) {
                LuckFit fit = LuckFit.forModel(m);
                completes = (fit.isGood(lgt) && !m.grp(group(lgt)).active) || (fit.isGood(lzt) && !m.grp(lzg).active);
            }
        }
        f.put("luck.completesPattern", completes);
        f.put("luck.completePatternHarmful", completes && (harms || awayU));

        boolean changes = false;
        String pe = m.godE(m.patternGod);
        for (String type : List.of("SANHE", "SANHUI")) {
            for (List<String> fr : t.relations(type)) {
                if (!fr.contains(lz) || !fr.contains(m.zhi[1]) || lz.equals(m.zhi[1])) continue;
                String third = fr.stream().filter(z -> !z.equals(lz) && !z.equals(m.zhi[1])).findFirst().orElseThrow();
                boolean haveThird = Arrays.asList(m.zhi).contains(third);
                boolean haveLuck = Arrays.asList(m.zhi).contains(lz);
                if (haveThird && !haveLuck && !t.element(fr.get(1)).equals(pe)) changes = true;
            }
        }
        boolean hiddenStem = false, exposed = false;
        for (int i = 0; i < m.n; i++) {
            if (m.gan[i].equals(lg)) exposed = true;
            List<BaziTables.Hidden> hs = t.hidden(m.zhi[i]);
            for (int k = 1; k < hs.size(); k++) if (hs.get(k).gan().equals(lg)) hiddenStem = true;
        }
        boolean reveals = hiddenStem && !exposed;
        if (reveals && bad(lgr) && m.status.equals("SUCCESS")) changes = true;
        f.put("luck.changesPattern", changes);
        String revRole = !reveals ? "NONE" : good(lgr) ? "GOOD" : bad(lgr) ? "BAD" : "NONE";
        f.put("luck.revealedRole", revRole);
        String pfit = LuckFit.forModel(m).fit(lgt, lzt);
        f.put("luck.patternFit", pfit);
        f.put("luck.changePatternBeneficial", changes && (pfit.equals("GOOD") || (supports && !harms)));
        f.put("luck.bridges", m.bridge.equals("MISSING") && (group(lgt).equals(m.bridgeGroup) || lzg.equals(m.bridgeGroup)));
        String ge = t.element(lg), ze = t.element(lz);
        boolean revRescued = false;
        if (revRole.equals("BAD")) {
            for (int i : m.stems()) {
                if (m.rel.bound[i] || !good(m.role(m.ganGod[i]))) continue;
                if (t.paired("HE", m.gan[i], lg) || BaziTables.controls(m.eOf(m.gan[i]), ge)) { revRescued = true; break; }
            }
        }
        f.put("luck.revealedRescued", revRescued);
        f.put("luck.adjustsClimate", m.urgent && !m.satisfied && (ge.equals(m.needE) || ze.equals(m.needE)));
        String sb = "NONE";
        if (good(lzr) && BaziTables.controls(ge, ze)) sb = "GAITOU";
        else if (good(lgr) && (BaziTables.controls(ze, ge) || "绝".equals(t.stage(lg, lz)))) sb = "JIEJIAO";
        f.put("luck.stemBranch", sb);
        boolean transition = false;
        if (prev != null) {
            String step = prev.substring(1) + lz;
            transition = Set.of("丑寅", "辰巳", "未申", "戌亥").contains(step) || (prev.charAt(0) == '癸' && lg.equals("甲"));
        }
        f.put("luck.transition", transition);
    }

    private boolean tianKeDiChong(String a, String b) {
        String ea = t.element(a.substring(0, 1)), eb = t.element(b.substring(0, 1));
        return (BaziTables.controls(ea, eb) || BaziTables.controls(eb, ea)) && t.paired("CHONG", a.substring(1), b.substring(1));
    }

    /**
     * Adds luck features for one decade (十年大运). The previous step is the preceding decade,
     * or the month pillar for the first decade, so 转角接木 (luck.transition) is judged at the decade's start.
     */
    public ChartFeatures withDecade(Chart c, ChartFeatures base, Chart.Decade dec) {
        ChartModel m = model(c);
        ChartFeatures f = base.copy();
        String prev = c.pillars().month().ganZhi();
        if (c.luck() != null && c.luck().decades() != null)
            for (Chart.Decade d : c.luck().decades()) if (d.index() == dec.index() - 1) prev = d.ganZhi();
        luck(m, f, dec.ganZhi(), prev);
        return f;
    }

    /** Adds luck and year features for a target year. */
    public ChartFeatures withYear(Chart c, ChartFeatures base, int year) {
        Chart.Decade dec = decadeFor(c, year);
        String prev = null;
        if (dec != null && year == dec.startYear()) {
            prev = c.pillars().month().ganZhi();
            for (Chart.Decade d : c.luck().decades()) if (d.index() == dec.index() - 1) prev = d.ganZhi();
        }
        return withYear(c, base, year, dec == null ? null : dec.ganZhi(), prev);
    }

    public ChartFeatures withYear(Chart c, ChartFeatures base, int year, String luckGz) {
        return withYear(c, base, year, luckGz, null);
    }

    private ChartFeatures withYear(Chart c, ChartFeatures base, int year, String luckGz, String prev) {
        ChartModel m = model(c);
        ChartFeatures f = base.copy();
        String ygz = BaziTables.ganZhi(BaziTables.yearIndex(year));
        String yg = ygz.substring(0, 1), yz = ygz.substring(1);
        String ygt = m.godOf(yg), yzt = m.godOf(t.mainStem(yz));
        String ygr = m.role(ygt), yzr = m.role(yzt);
        f.withSanmingYear(t, c.pillars().day().ganZhi(), ygz);
        f.put("year.gan", yg);
        f.put("year.zhi", yz);
        f.put("year.ganTenGod", ygt);
        f.put("year.zhiMainTenGod", yzt);
        f.put("year.ganRole", ygr);
        f.put("year.zhiRole", yzr);
        // 太岁重天干
        f.put("year.supportsUseful", good(ygr) || (good(yzr) && !bad(ygr)));
        f.put("year.harmsUseful", bad(ygr) && !good(yzr));

        boolean clashUseful = false, fu = false, fan = false;
        for (int i = 0; i < m.n; i++) {
            if (good(m.role(m.zhiGod[i])) && t.paired("CHONG", yz, m.zhi[i])) clashUseful = true;
            String p = m.gan[i] + m.zhi[i];
            if (p.equals(ygz)) fu = true;
            if (tianKeDiChong(ygz, p)) fan = true;
        }
        f.put("year.clashesUsefulPosition", clashUseful);
        f.put("year.dayOffendsYear", BaziTables.controls(m.dmE, t.element(yg)));
        f.put("year.rescued", m.grp("官煞").active || m.grp("食伤").active || m.rel.dayMasterPartner >= 0);
        boolean tk = tianKeDiChong(ygz, m.gan[2] + m.zhi[2]) || (luckGz != null && tianKeDiChong(ygz, luckGz));
        f.put("year.tianKeDiChong", tk);
        f.put("year.zhengTaiSui", tk);
        f.put("year.fanYin", fan);
        f.put("year.fuYin", fu || ygz.equals(luckGz));

        if (luckGz != null) {
            luck(m, f, luckGz, prev);
            String lg = luckGz.substring(0, 1), lz = luckGz.substring(1);
            String lgt = m.godOf(lg), lzt = m.godOf(t.mainStem(lz));
            boolean chong = t.paired("CHONG", yz, lz);
            boolean heG = t.paired("HE", yg, lg), heZ = t.paired("LIUHE", yz, lz);
            String ey = t.element(yg), el = t.element(lg);
            boolean zhan = BaziTables.controls(ey, el) || BaziTables.controls(el, ey);
            boolean haoG = ey.equals(el), haoZ = t.element(yz).equals(t.element(lz));
            String relation = chong ? "CHONG" : heG || heZ ? "HE" : zhan ? "ZHAN" : haoG || haoZ ? "HAO" : "NONE";
            f.put("year.clashesLuck", chong);
            f.put("year.combinesLuck", heG || heZ);
            f.put("year.luckRelation", relation);
            f.put("year.generatesLuck", BaziTables.generates(ey, el) || BaziTables.generates(el, ey));
            String outcome = "NEUTRAL";
            switch (relation) {
                case "CHONG", "ZHAN" -> {
                    String a = chong ? yzt : ygt, b = chong ? lzt : lgt;
                    String ra = m.role(a), rb = m.role(b);
                    if (good(ra) != good(rb)) {
                        String g = good(ra) ? a : b, o = good(ra) ? b : a;
                        String ge = m.godE(g), oe = m.godE(o);
                        boolean rescued = false;
                        String gb = chong ? (good(ra) ? yz : lz) : null;
                        if (gb != null) for (int i = 0; i < m.n; i++) if (t.paired("LIUHE", gb, m.zhi[i])) rescued = true;
                        if (rescued) outcome = "GOOD";
                        else if (BaziTables.controls(oe, ge)) outcome = "BAD";
                        else if (BaziTables.controls(ge, oe) || m.sh(ge) >= m.sh(oe)) outcome = "GOOD";
                        else outcome = "BAD";
                    }
                }
                case "HE" -> {
                    String a = heG ? ygt : yzt, b = heG ? lgt : lzt;
                    String ra = m.role(a), rb = m.role(b);
                    if (heG) {
                        String tr = m.gRole(m.eGroup(RelationAnalyzer.transformElement(yg)));
                        if (good(tr)) outcome = "GOOD";
                        else if (good(ra) || good(rb) || bad(tr)) outcome = "BAD";
                    } else if (good(ra) || good(rb)) outcome = "GOOD";
                    else if (bad(ra) || bad(rb)) outcome = "BAD";
                }
                case "HAO" -> {
                    String r = m.role(haoG ? ygt : yzt);
                    outcome = good(r) ? "GOOD" : bad(r) ? "BAD" : "NEUTRAL";
                }
                default -> {}
            }
            f.put("year.luckOutcome", outcome);
        } else {
            f.put("year.clashesLuck", false);
            f.put("year.combinesLuck", false);
            f.put("year.luckRelation", "NONE");
            f.put("year.luckOutcome", "NEUTRAL");
            f.put("year.generatesLuck", false);
        }
        return f;
    }

    public static Chart.Decade decadeFor(Chart c, int year) {
        for (Chart.Decade d : c.luck().decades()) {
            if (d.startYear() != null && year >= d.startYear() && year <= d.endYear()) return d;
        }
        return null;
    }
}
