package com.foresight.engine.hepan;

import com.foresight.dto.Chart;
import com.foresight.dto.Hepan;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.qiongtong.QtRuleSet;
import com.foresight.engine.qiongtong.QtTables;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleRepository;
import com.foresight.engine.sanming.SanmingEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/** 八字合盘：只比较两张命盘的干支事实，结论全部来自固定模板。 */
@Component
public class HepanEngine {
    public static final List<String> SECTIONS = List.of("DAY_MASTER", "RELATIONS", "TEN_GODS", "TIAO_HOU", "USEFUL_GOD", "PALACE");
    static final List<String> PAIR_TYPES = List.of("HE", "LIUHE", "CHONG", "XING", "HAI");
    static final List<String> ORDER = List.of("HE", "LIUHE", "SANHE", "CHONG", "XING", "HAI");
    private static final List<String> GROUPS = List.copyOf(BaziTables.GROUPS.keySet());

    private record Pos(String key, String gan, String zhi) {}
    private record Side(String code, String label, Chart chart, List<Pos> pos) {
        String dm() { return chart.dayMaster(); }
        String dayZhi() { return chart.pillars().day().zhi(); }
        boolean hasZhi(String z) { return pos.stream().anyMatch(p -> p.zhi().equals(z)); }
    }

    private final BaziTables t;
    private final QtRuleSet qt;
    private final HepanRules rules;
    private com.fasterxml.jackson.databind.JsonNode extra;

    @Autowired
    public HepanEngine(BaziTables t, TiaoHouEngine tiaoHou, RuleRepository repo, SanmingEngine sanming) {
        this(t, tiaoHou.ruleSet(), new HepanRules(concat(repo.get().rules(), sanming.ruleSet().rules())));
    }

    /** 仅在 Spring 容器中启用补录内容。 */
    @Autowired
    void enableSupplement() {
        extra = com.foresight.output.ContentCatalog.INSTANCE.file("hepan");
    }

    public HepanEngine(BaziTables t, QtRuleSet qt, HepanRules rules) {
        this.t = t; this.qt = qt; this.rules = rules;
    }

    private static List<Rule> concat(List<Rule> a, List<Rule> b) {
        List<Rule> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    public HepanRules rules() { return rules; }

    public Hepan.Party party(String code, Long profileId, String profileName, Chart chart) {
        return new Hepan.Party(code, rules.text("side." + code), profileId, profileName, chart);
    }

    public Hepan.Result compare(Hepan.Party pa, Hepan.Party pb) { return compare(pa, pb, true); }

    /** withTiaoHou 为 false（穷通调候板块关闭）时不输出调候互补。 */
    public Hepan.Result compare(Hepan.Party pa, Hepan.Party pb, boolean withTiaoHou) {
        Side a = side(pa), b = side(pb);
        List<Hepan.Section> sections = new ArrayList<>();
        sections.add(section("DAY_MASTER", List.of(dayMaster(a, b))));
        sections.add(section("RELATIONS", relations(a, b)));
        sections.add(section("TEN_GODS", List.of(tenGod(b, a), tenGod(a, b))));
        if (withTiaoHou) sections.add(section("TIAO_HOU", List.of(tiaoHou(a, b), tiaoHou(b, a))));
        sections.add(section("USEFUL_GOD", List.of(usefulGod(a, b), usefulGod(b, a))));
        sections.add(section("PALACE", List.of(palace(a, b))));
        if (extra != null) {
            List<Hepan.Item> more = supplement(a, b);
            if (!more.isEmpty()) sections.add(new Hepan.Section("SUPPLEMENT", com.foresight.output.ContentCatalog.SECTION_TITLE,
                    "《三命通会》中与神煞有关的旧说，仅作文献参考。", more, null));
        }
        List<String> notices = new ArrayList<>();
        for (Side s : List.of(a, b)) if (s.pos().size() < 4) notices.add(rules.text("notice.noHour", Map.of("side", s.label())));
        notices.add(rules.text("notice.scope"));
        return new Hepan.Result(rules.version(), pa, pb, sections, List.copyOf(notices));
    }

    private List<Hepan.Item> supplement(Side a, Side b) {
        List<Hepan.Item> out = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode r : extra) {
            for (Side x : List.of(a, b)) {
                Side y = x == a ? b : a;
                String g = r.path("gender").asText("ANY");
                if (!g.equals("ANY") && !g.equals(x.chart().gender().name())) continue;
                String fact = null;
                if (r.path("kind").asText().equals("DAY")) {
                    String day = x.dm() + x.dayZhi();
                    if (com.foresight.output.ContentCatalog.list(r.path("days")).contains(day)) fact = x.label() + "日柱" + day;
                } else {
                    boolean byGan = r.path("base").asText().equals("dayGan");
                    String base = byGan ? x.dm() : x.pos().get(0).zhi();
                    for (var e : r.path("map").properties())
                        if (e.getKey().contains(base) && e.getValue().asText().contains(y.dayZhi()))
                            fact = x.label() + (byGan ? "日干" : "年支") + base + "，" + y.label() + "日支" + y.dayZhi();
                }
                if (fact == null) continue;
                out.add(new Hepan.Item("SUPPLEMENT", r.path("title").asText(), List.of(fact), List.of(), true, r.path("text").asText(),
                        r.path("plainText").asText().replace("{a}", x.label()).replace("{b}", y.label()),
                        List.of(r.path("id").asText()), com.foresight.output.ContentCatalog.citations(r), null));
            }
        }
        return out;
    }

    private static Side side(Hepan.Party p) {
        Chart.Pillars ps = p.chart().pillars();
        List<Pos> pos = new ArrayList<>();
        pos.add(new Pos("year", ps.year().gan(), ps.year().zhi()));
        pos.add(new Pos("month", ps.month().gan(), ps.month().zhi()));
        pos.add(new Pos("day", ps.day().gan(), ps.day().zhi()));
        if (ps.hour() != null) pos.add(new Pos("hour", ps.hour().gan(), ps.hour().zhi()));
        return new Side(p.side(), p.label(), p.chart(), pos);
    }

    private Hepan.Section section(String key, List<Hepan.Item> items) {
        return new Hepan.Section(key, rules.text("sec." + key), rules.text("intro." + key), List.copyOf(items),
                items.isEmpty() ? rules.text("empty." + key) : null);
    }

    private Hepan.Item item(String type, String title, List<String> facts, List<Hepan.Link> links, HepanRules.Basis b, Map<String, String> v) {
        if (b == null) return new Hepan.Item(type, title, List.copyOf(facts), List.copyOf(links), false, null, null, List.of(), List.of(), rules.text("factOnly"));
        return new Hepan.Item(type, title, List.copyOf(facts), List.copyOf(links), true,
                HepanRules.fill(b.conclusion(), v), HepanRules.fill(b.plainText(), v), b.ruleIds(), b.citations(), null);
    }

    private String el(String e) { return rules.text("el." + e); }
    private String pn(String p) { return rules.text("pos." + p); }

    private static Map<String, String> vars(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private Hepan.Item dayMaster(Side a, Side b) {
        String ea = t.element(a.dm()), eb = t.element(b.dm());
        Map<String, String> v = vars("a", a.dm(), "b", b.dm(), "aEl", el(ea), "bEl", el(eb));
        if (ea.equals(eb)) {
            v.put("el", el(ea));
            return item("SAME", rules.text("dm.title.SAME", v), List.of(rules.text("dm.fact.SAME", v)), List.of(), rules.basis("dm.same"), v);
        }
        boolean gen = BaziTables.generates(ea, eb) || BaziTables.generates(eb, ea);
        boolean forward = gen ? BaziTables.generates(ea, eb) : BaziTables.controls(ea, eb);
        String from = forward ? ea : eb, to = forward ? eb : ea;
        v.put("from", (forward ? a : b).label());
        v.put("to", (forward ? b : a).label());
        v.put("fromEl", el(from));
        v.put("toEl", el(to));
        String k = gen ? "GEN" : "CTL";
        HepanRules.Basis basis;
        if (gen) basis = rules.basis("dm.gen." + to);
        else {
            basis = rules.basis("dm.ctl." + to + "_" + from);
            if (basis == null) basis = rules.basis("dm.ctl");
        }
        String type = (gen ? "GENERATE_" : "CONTROL_") + (forward ? "A_TO_B" : "B_TO_A");
        return item(type, rules.text("dm.title." + k, v), List.of(rules.text("dm.fact." + k, v)), List.of(), basis, v);
    }

    private List<Hepan.Item> relations(Side a, Side b) {
        Map<String, List<String>> facts = new HashMap<>();
        Map<String, List<Hepan.Link>> links = new HashMap<>();
        for (String type : PAIR_TYPES) {
            boolean stem = type.equals("HE");
            for (Pos x : a.pos()) for (Pos y : b.pos()) {
                String vx = stem ? x.gan() : x.zhi(), vy = stem ? y.gan() : y.zhi();
                if (!t.paired(type, vx, vy)) continue;
                facts.computeIfAbsent(type, k -> new ArrayList<>()).add(rules.text(stem ? "rel.fact.HE" : "rel.fact.branch",
                        vars("pa", pn(x.key()), "pb", pn(y.key()), "x", vx, "y", vy, "word", rules.text("rel.word." + type))));
                links.computeIfAbsent(type, k -> new ArrayList<>()).add(new Hepan.Link(type,
                        List.of(new Hepan.Member(a.code(), x.key(), vx), new Hepan.Member(b.code(), y.key(), vy))));
            }
        }
        for (List<String> g : t.relations("SANHE")) {
            boolean full = g.stream().allMatch(z -> a.hasZhi(z) || b.hasZhi(z));
            if (!full || g.stream().allMatch(a::hasZhi) || g.stream().allMatch(b::hasZhi)) continue;
            List<Hepan.Member> members = new ArrayList<>();
            List<String> ma = members(a, g, members), mb = members(b, g, members);
            facts.computeIfAbsent("SANHE", k -> new ArrayList<>()).add(rules.text("rel.fact.SANHE",
                    vars("group", String.join("", g), "el", el(t.element(g.get(1))), "a", String.join("、", ma), "b", String.join("、", mb))));
            links.computeIfAbsent("SANHE", k -> new ArrayList<>()).add(new Hepan.Link("SANHE", List.copyOf(members)));
        }
        List<Hepan.Item> out = new ArrayList<>();
        for (String type : ORDER) {
            if (!facts.containsKey(type)) continue;
            out.add(item(type, rules.text("rel.title." + type), facts.get(type), links.get(type), rules.basis("rel." + type), Map.of()));
        }
        return out;
    }

    private List<String> members(Side s, List<String> g, List<Hepan.Member> out) {
        List<String> text = new ArrayList<>();
        for (Pos p : s.pos()) if (g.contains(p.zhi())) {
            out.add(new Hepan.Member(s.code(), p.key(), p.zhi()));
            text.add(rules.text("rel.member", vars("p", pn(p.key()), "x", p.zhi())));
        }
        return text;
    }

    private static Map<String, String> pair(Side self, Side other) {
        return vars("self", self.label(), "other", other.label(), "s", self.dm(), "o", other.dm());
    }

    private Hepan.Item tenGod(Side self, Side other) {
        String god = t.tenGod(self.dm(), other.dm());
        Map<String, String> v = pair(self, other);
        v.put("god", god);
        return item(god, rules.text("god.title", v), List.of(rules.text("god.fact", v)), List.of(), rules.basis("god." + god), v);
    }

    private Hepan.Item tiaoHou(Side self, Side other) {
        String m = self.chart().pillars().month().zhi();
        QtRuleSet.Cell cell = qt.byKey().get(QtTables.cellKey(self.dm(), m));
        Map<String, String> v = pair(self, other);
        String title = rules.text("th.title", v);
        if (cell == null || cell.primaryStems().isEmpty()) return item("UNKNOWN", title, List.of(), List.of(), null, v);
        v.put("m", m);
        v.put("monthName", cell.monthName());
        v.put("el", el(t.element(self.dm())));
        v.put("stems", String.join("、", cell.primaryStems()));
        List<String> facts = new ArrayList<>(List.of(rules.text("th.fact", v)));
        List<String> found = new ArrayList<>();
        for (String stem : cell.primaryStems()) {
            List<String> shown = new ArrayList<>(), hidden = new ArrayList<>();
            for (Pos p : other.pos()) {
                if (p.gan().equals(stem)) shown.add(rules.text("th.where.gan", Map.of("p", pn(p.key()))));
                if (t.mainStem(p.zhi()).equals(stem)) hidden.add(rules.text("th.where.zhi", Map.of("p", pn(p.key()))));
            }
            if (shown.isEmpty() && hidden.isEmpty()) continue;
            found.add(stem);
            v.put("stem", stem);
            if (!shown.isEmpty()) { v.put("where", String.join("、", shown)); facts.add(rules.text("th.fact.stem", v)); }
            if (!hidden.isEmpty()) { v.put("where", String.join("、", hidden)); facts.add(rules.text("th.fact.hidden", v)); }
        }
        boolean any = !found.isEmpty();
        if (!any) facts.add(rules.text("th.fact.none", v));
        v.put("found", String.join("、", found));
        String conclusion = rules.text(any ? "th.concl.found" : "th.concl.none", v);
        return item(any ? "PROVIDED" : "NOT_PROVIDED", title, facts, List.of(), rules.tiaoHou(cell, conclusion), v);
    }

    private static String groupElement(String dmElement, String group) {
        return BaziTables.ELEMENTS.get((BaziTables.ELEMENTS.indexOf(dmElement) + GROUPS.indexOf(group)) % 5);
    }

    private String groups(String dmElement, List<String> gs) {
        if (gs == null || gs.isEmpty()) return rules.text("ug.fact.none");
        return String.join("、", gs.stream().map(g -> rules.text("ug.group", vars("group", g, "el", el(groupElement(dmElement, g))))).toList());
    }

    private Hepan.Item usefulGod(Side self, Side other) {
        String es = t.element(self.dm()), eo = t.element(other.dm());
        String group = BaziTables.group(t.tenGod(self.dm(), other.dm()));
        Map<String, String> v = pair(self, other);
        v.put("el", el(eo));
        v.put("group", group);
        String title = rules.text("ug.title", v);
        Chart.Features f = self.chart().features();
        String useful = f == null || f.usefulGod() == null ? null : BaziTables.group(f.usefulGod());
        if (useful == null) return item("UNKNOWN", title, List.of(rules.text("ug.fact.missing", v)), List.of(), null, v);
        v.put("useful", f.usefulGod());
        v.put("usefulEl", el(groupElement(es, useful)));
        v.put("fav", groups(es, f.favorable()));
        v.put("unfav", groups(es, f.unfavorable()));
        String role = group.equals(useful) ? "USEFUL"
                : f.favorable() != null && f.favorable().contains(group) ? "FAVORABLE"
                : f.unfavorable() != null && f.unfavorable().contains(group) ? "UNFAVORABLE" : "IDLE";
        String key = switch (role) { case "USEFUL", "FAVORABLE" -> "ug.good"; case "UNFAVORABLE" -> "ug.bad"; default -> "ug.idle"; };
        return item(role, title, List.of(rules.text("ug.fact.base", v), rules.text("ug.fact." + role, v)), List.of(), rules.basis(key), v);
    }

    private Hepan.Item palace(Side a, Side b) {
        String x = a.dayZhi(), y = b.dayZhi();
        Map<String, String> v = vars("x", x, "y", y, "xe", el(t.element(x)), "ye", el(t.element(y)));
        List<String> facts = new ArrayList<>();
        List<Hepan.Link> links = new ArrayList<>();
        List<Hepan.Member> mem = List.of(new Hepan.Member(a.code(), "day", x), new Hepan.Member(b.code(), "day", y));
        for (String type : List.of("LIUHE", "CHONG", "XING", "HAI")) {
            if (!t.paired(type, x, y)) continue;
            v.put("word", rules.text("rel.word." + type));
            facts.add(rules.text("palace.fact", v));
            links.add(new Hepan.Link(type, mem));
        }
        if (!x.equals(y)) for (List<String> g : t.relations("SANHE")) if (g.contains(x) && g.contains(y)) {
            v.put("group", String.join("", g));
            facts.add(rules.text("palace.fact.sanhe", v));
            links.add(new Hepan.Link("SANHE", mem));
        }
        String type = links.isEmpty() ? (x.equals(y) ? "SAME" : "NONE") : links.get(0).type();
        if (links.isEmpty()) facts.add(rules.text(x.equals(y) ? "palace.fact.same" : "palace.fact.none", v));
        facts.add(rules.text("palace.fact.elements", v));
        return item(type, rules.text("palace.title", v), facts, links, rules.basis("palace." + type), v);
    }
}
