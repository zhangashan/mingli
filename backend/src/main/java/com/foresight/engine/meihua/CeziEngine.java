package com.foresight.engine.meihua;

import com.foresight.domain.Times;
import com.foresight.dto.Cezi.*;
import com.foresight.engine.meihua.CeziRuleSet.Choice;
import com.foresight.engine.meihua.CeziRuleSet.Rule;
import com.foresight.engine.meihua.CeziRuleSet.Shape;
import com.foresight.engine.meihua.CeziRuleSet.Topic;
import com.foresight.engine.meihua.MeihuaEngine.Moment;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.exception.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

import static com.foresight.engine.meihua.MeihuaInputs.clean;
import static com.foresight.engine.meihua.MeihuaRuleSet.ELEMENTS;

/** 测字引擎：无状态，按字形表派生特征，只输出命中的古籍条目。 */
@Component
public class CeziEngine {
    public static final String MODULE = "MEIHUA";
    static final String TRUE_ELEMENT_NOTE = "MH-REN-C-210", WALK_WATER = "MH-REN-D-122";
    private static final int MAX_TRIGRAMS = 3, MAX_GENERAL = 8, MAX_RELEASED = 4, V = 1, N = 4, DOT = 6;
    private static final Map<String, String> TRUE_CHARS = Map.of("金", "METAL", "木", "WOOD", "水", "WATER", "火", "FIRE", "土", "EARTH");
    private static final Map<String, String> SEASONS = Map.of("SPRING", "春", "SUMMER", "夏", "AUTUMN", "秋", "WINTER", "冬");
    private static final Map<String, String> STATES = Map.of("WANG", "旺", "XIANG", "相", "XIU", "休", "QIU", "囚");
    private static final Map<String, String> STRUCT_CODE = Map.of("S", "SINGLE", "L", "LEFT_RIGHT", "T", "TOP_BOTTOM", "H", "SEMI_ENCLOSED", "E", "ENCLOSED");
    private static final Map<String, String> STRUCT_NAME = Map.of("S", "整体结构", "L", "左右结构", "T", "上下结构", "H", "半包围结构", "E", "全包围结构");
    private static final Set<String> HEAD_DOTS = set("亠宀广疒立文穴方言衣户戶高主之永良亦亡亥玄六市立心意");
    private static final Set<String> OMEN_PATHS = Set.of("context.heard", "context.seen", "context.weather", "context.place",
            "context.direction");
    private static final Map<String, String> GOD_FORMS = Map.of("ZHUQUE", "SHORT_SHARP_LEFT", "GOUCHEN", "BOW_HOOK",
            "TENGSHE", "SERPENTINE", "BAIHU", "OPEN_WIDE_FORM");

    private final CeziRuleSet s;
    private final MeihuaRuleSet m;
    private final XlrRules strokes;
    private final List<Rule> recognizers = new ArrayList<>(), readings = new ArrayList<>();
    private final Meta meta;

    @Autowired
    public CeziEngine(@Value("${foresight.meihua.location:" + MeihuaLoader.DEFAULT_LOCATION + "}") String location,
                      MeihuaEngine meihua, XlrRules strokes) {
        this(CeziRuleSet.loadReleased(location), meihua.ruleSet(), strokes);
    }

    public CeziEngine(CeziRuleSet s, MeihuaRuleSet m, XlrRules strokes) {
        this.s = s; this.m = m; this.strokes = strokes;
        for (Rule r : s.core) {
            if (!r.evaluable()) continue;
            if (r.output().has("trigram") || r.output().has("sixGod")) recognizers.add(r);
            // 纯映射条目（配五行、取主神用神的方法）不作为解读输出。
            else if (!r.output().has("element") && !r.output().has("basis") && !r.output().has("yong") && !r.output().has("role")) readings.add(r);
        }
        this.meta = buildMeta();
    }

    private static Set<String> set(String x) { return new HashSet<>(CeziRuleSet.chars(x)); }

    public CeziRuleSet ruleSet() { return s; }
    public Meta meta() { return meta; }

    private static List<Option> options(Map<String, Choice> c) { return c.values().stream().map(x -> new Option(x.code(), x.label())).toList(); }
    private static boolean general(Rule r) { return r.category().equals("通用拆字法"); }
    private String name(String e) { return m.elementNames.get(e); }

    private Meta buildMeta() {
        List<TopicOption> t = new ArrayList<>();
        for (Topic x : s.topics.values()) {
            long n = s.practice.stream().filter(r -> s.matches.containsKey(r.id())
                    && (x.categories().isEmpty() ? general(r) : x.categories().contains(r.category()))).count();
            if (x.core() != null) n += readings.stream().filter(r -> s.coreTopics.getOrDefault(r.id(), Set.of()).contains(x.core())).count();
            t.add(new TopicOption(x.code(), x.title(), (int) n));
        }
        return new Meta(MeihuaRuleSet.VERSION, MODULE, CeziRuleSet.SOURCE, s.counts, t, options(s.styles), options(s.spacings),
                options(s.shapes), options(s.omens), options(s.directions),
                ELEMENTS.stream().map(e -> new Option(e, name(e))).toList(), s.disclaimer);
    }

    public Result divine(Request req) { return divine(req, Times.now()); }

    /** 同一组字、时间与书写选项下切换专题，视为续看。 */
    public static String fingerprint(Result r) {
        return "cezi|" + r.input() + "|" + r.castTime() + "|" + String.join(",", r.context().choices());
    }

    private static Choice choice(Map<String, Choice> all, String raw, String field, String msg) {
        String v = clean(raw);
        if (v == null) return null;
        Choice c = all.get(v);
        if (c == null) throw ApiException.invalid(field, msg);
        return c;
    }

    static String input(String raw) {
        StringBuilder b = new StringBuilder();
        if (raw != null) for (char c : raw.toCharArray()) {
            if (MeihuaEngine.ignorable(c)) continue;
            if (c < 0x4E00 || c > 0x9FFF) throw ApiException.invalid("text", "测字只支持汉字，请去掉字母、数字或生僻扩展字");
            b.append(c);
        }
        if (b.isEmpty()) throw ApiException.invalid("text", "请输入汉字");
        if (b.length() > 3) throw ApiException.invalid("text", "测字请输入 1–3 个汉字");
        return b.toString();
    }

    private static final class Shared {
        final Map<String, Object> facts = new HashMap<>();
        final Set<String> features = new HashSet<>(), forms = new HashSet<>();
        final Map<String, Entry> waiying = new LinkedHashMap<>(), general = new LinkedHashMap<>(), topical = new LinkedHashMap<>();
        Topic topic; Choice shape; String own; Rule wx; boolean many, defectsByStyle;
    }

    Result divine(Request req, LocalDateTime now) {
        String in = input(req.text());
        String tc = clean(req.topic());
        Shared sh = new Shared();
        Topic topic = sh.topic = s.topics.get(tc == null ? "GENERAL" : tc);
        if (topic == null) throw ApiException.invalid("topic", "不支持的测字专题");
        sh.many = in.length() > 1;
        Map<String, Object> f = sh.facts;
        List<String> notes = new ArrayList<>(), chosen = new ArrayList<>();
        Set<String> tags = new HashSet<>(), defects = new HashSet<>(), heard = new HashSet<>(), seen = new HashSet<>();

        for (Choice c : Arrays.asList(choice(s.styles, req.style(), "style", "书写风格无效"),
                choice(s.spacings, req.spacing(), "spacing", "笔画疏密无效"))) {
            if (c == null) continue;
            tags.addAll(c.tags()); sh.forms.addAll(c.forms()); defects.addAll(c.defects()); sh.features.addAll(c.features());
            chosen.add(c.label());
        }
        sh.defectsByStyle = defects.contains("CURSIVE");
        sh.shape = choice(s.shapes, req.shape(), "shape", "字形体态无效");
        if (sh.shape != null) chosen.add("字形" + sh.shape.label());

        List<String> omens = req.omens() == null ? List.of() : req.omens();
        if (omens.size() > 3) throw ApiException.invalid("omens", "书写时的所见所闻最多选 3 项");
        TreeSet<String> sorted = new TreeSet<>();
        for (String o : omens) sorted.add(o == null ? "" : o.strip());
        for (String o : sorted) {
            Choice c = s.omens.get(o);
            if (c == null) throw ApiException.invalid("omens", "所见所闻无效");
            chosen.add(c.label());
            switch (c.kind()) {
                case "heard" -> heard.add(c.code());
                case "seen" -> seen.add(c.code());
                case "defect" -> { defects.add(c.code()); if (c.code().equals("INCOMPLETE")) sh.features.add("INCOMPLETE"); }
                default -> {
                    if (f.put("context." + c.kind(), c.code()) != null)
                        throw ApiException.invalid("omens", c.kind().equals("weather") ? "天晴与下雨只能选一项" : "书写场所只能选一处");
                }
            }
        }
        Choice dir = choice(s.directions, req.direction(), "direction", "方位无效");
        if (dir != null) { f.put("context.direction", dir.code()); chosen.add("外应在" + dir.label()); }
        sh.own = clean(req.ownElement());
        if (sh.own != null) {
            if (!ELEMENTS.contains(sh.own)) throw ApiException.invalid("ownElement", "本人五行无效");
            chosen.add("本人属" + name(sh.own));
        }

        Moment mo = MeihuaEngine.momentAt(req.datetime(), now, notes);
        String hour = MeihuaRuleSet.ZHI.get(mo.hourNum - 1), season = MeihuaFeatures.season(mo.monthZhi);
        boolean day = mo.hourNum >= 4 && mo.hourNum <= 9;
        f.put("context.season", season);
        f.put("context.hourZhi", hour);
        f.put("context.timeOfDay", day ? "DAY" : "NIGHT");
        f.put("context.heard", heard); f.put("context.seen", seen);
        f.put("style.tags", tags); f.put("stroke.forms", sh.forms); f.put("writing.defects", defects);
        f.put("writing.count", (long) in.length());
        if (topic.core() != null) f.put("topic", topic.core());
        sh.wx = s.wangxiang.get("辰戌丑未".contains(mo.monthZhi) ? "EARTH_MONTH" : season);

        List<Glyph> glyphs = new ArrayList<>();
        List<Entry> topicR = new ArrayList<>(), generalR = new ArrayList<>();
        Set<Character> done = new HashSet<>();
        for (char c : in.toCharArray()) if (done.add(c)) glyphs.add(glyph(c, sh, topicR, generalR));
        topicR.addAll(0, sh.topical.values());
        generalR.addAll(0, sh.general.values());

        String stem = mo.dayGz.substring(0, 1);
        String daySpirit = s.spiritNames.get(s.spiritStart.get(stem).str("startSpirit"));
        String stemEl = s.ganzhiElement.get(stem), hourEl = s.ganzhiElement.get(hour);
        Context ctx = new Context(season, SEASONS.get(season), day ? "DAY" : "NIGHT", hour + "时", name(stemEl), name(hourEl), daySpirit, List.copyOf(chosen));

        List<Entry> refs = new ArrayList<>();
        refs.add(sh.wx.view(null, mo.monthZhi + "月"));
        if (glyphs.stream().anyMatch(g -> "WATER".equals(g.element().element()))) refs.add(s.waterSeason.get(season).view(null, "字形属水"));
        Glyph g0 = glyphs.get(0);
        String first = g0.element().element();
        if (first != null && first.equals(m.generates.get(hourEl)))
            refs.add(s.methods.get("HOUR_GENERATES_YONG").view(null, hour + "时属" + name(hourEl) + "，生" + name(first) + "；此处以字形五行代作用神参看"));
        if (!topic.health() && !g0.trigrams().isEmpty()) refs.add(s.najia.get(g0.trigrams().get(0).name()).view(null, "首取" + g0.trigrams().get(0).name() + "卦"));

        List<Entry> methodNotes = new ArrayList<>();
        for (String id : topic.notes()) {
            methodNotes.add(s.rule(id).view(null, null));
            Rule more = s.companions.get(id);
            if (more != null) methodNotes.add(more.view(null, null));
        }
        methodNotes.add(s.methods.get("SELF_OTHER").view(null, null));
        for (String id : s.generalNotes) methodNotes.add(s.rule(id).view(null, null));

        notes.add("笔画数、结构与部件按输入的字形推算，字诀和古例另按对应的繁体字检索。");
        notes.add("五行依《辨别五行歌》及五行各式：横、勾属土，竖属木，撇属火，挑、捺和口形属金，点、水旁和走之底属水，四点属火；不带勾的折笔原书未明配，暂不计入。《花押赋》另有「勾金、点火、曲水」之说，两处配法不一。");
        notes.add("笔画构成由字形自动估算，并非实际笔迹；字形卦象和六神只列出能从字形辨认的部分。笔画卦按梅花字占惯例，以总笔画除八取余、配先天卦数，供对照。");

        return new Result(MeihuaRuleSet.VERSION, MODULE, in, topic.code(), topic.title(), Times.format(mo.time), mo.info(), ctx,
                glyphs, List.copyOf(topicR), List.copyOf(generalR), List.copyOf(sh.waiying.values()), refs, methodNotes,
                notes, topic.health() ? s.healthNotice : null, s.disclaimer);
    }

    private Rule evidenceFor(String el, int[] col, Set<String> comp) {
        if (el.equals("WATER") && comp.contains("辶")) return s.rule(WALK_WATER);
        Rule best = null;
        int n = 0;
        for (int i = 0; i < col.length; i++)
            if (s.columns[i] != null && col[i] > n && s.columns[i].str("element").equals(el)) { n = col[i]; best = s.columns[i]; }
        return best;
    }

    private static String hitOf(Set<String> want, Set<String> comp) {
        for (String c : comp) if (want.contains(c)) return c;
        return null;
    }

    private String formHit(String code, Set<String> comp) {
        for (CeziRuleSet.Form sf : s.spiritForms) if (sf.rule().str("sixSpirit").equals(code)) return hitOf(sf.components(), comp);
        return null;
    }

    private void addSpirit(List<Spirit> l, Set<String> gods, String code, Set<String> comp) {
        if (!gods.add(code)) return;
        String hit = formHit(code, comp);
        Rule duty = s.spiritDuty.get(code);
        l.add(new Spirit(code, s.spiritNames.get(code), (hit == null ? "取自书写笔势" : "含「" + hit + "」形")
                + (duty == null ? "" : "，旧说主" + duty.str("duty"))));
    }

    private void addTrigram(List<TrigramInfo> l, Set<String> used, Rule r, boolean health) {
        String code = r.output().get("trigram").asText();
        if (l.size() >= MAX_TRIGRAMS || !used.add(code)) return;
        var t = m.byCode.get(code).view();
        Rule nat = s.nature.get(t.name());
        List<Entry> refs = health ? List.of(nat.view(null, null)) : List.of(nat.view(null, null), s.images.get(t.name()).view(null, null));
        l.add(new TrigramInfo(code, t.number(), t.name(), t.symbol(), t.elementName(), nat.str("nature"), nat.str("image"), r.view(null, null), refs));
    }

    /** 梅花字占用笔画起卦的惯例：总笔画除八，余数取先天卦。 */
    private TrigramInfo numberTrigram(int total, boolean health) {
        int k = (total - 1) % 8 + 1;
        var t = m.gua(k).view();
        Rule nat = s.nature.get(t.name());
        List<Entry> refs = health ? List.of(nat.view(null, null)) : List.of(nat.view(null, null), s.images.get(t.name()).view(null, null));
        return new TrigramInfo(m.gua(k).code(), t.number(), t.name(), t.symbol(), t.elementName(), nat.str("nature"), nat.str("image"), null, refs);
    }

    private int size(String part) {
        if (part.length() != 1) return 0;
        return strokes.strokesOf(part.charAt(0));
    }

    private void derive(Shape g, String canon, Set<String> comp, int total, String el, Set<String> f) {
        String ch = g.ch();
        int[] col = g.columns();
        String lead = g.parts().isEmpty() ? ch : g.parts().get(0);
        if (col[V] == 2) f.add("PAIRED_VERTICALS");
        if (col[V] >= 4) f.add("MANY_VERTICALS");
        if (col[DOT] >= 4) f.add("MANY_DOTS");
        if (col[V] >= 3 && col[DOT] >= 3) f.add("DOT_HEAVY_VERTICAL");
        if (total <= 5) f.add("FEW_STROKES");
        if (total >= 16) f.add("MANY_STROKES");
        if (g.structure().equals("T") && g.parts().size() == 2 && size(g.parts().get(0)) > 0
                && size(g.parts().get(1)) >= size(g.parts().get(0)) + 3) f.add("LONG_LOWER");
        if (Set.of("人", "亻").contains(lead)) f.add("HAS_MAN_START");
        if (ch.equals("來") || canon.equals("來")) f.add("CHAR_LAI");
        if (ch.equals("行")) f.add("CHAR_XING");
        if (canon.equals("喜")) f.add("CHAR_XI");
        if (canon.equals("慶")) f.add("CHAR_QING");
        if (ch.equals("口")) f.add("CHAR_KOU");
        if (comp.contains("言") || comp.contains("訁")) f.add("HAS_YAN");
        if (HEAD_DOTS.contains(ch) || HEAD_DOTS.contains(lead)) f.add("HEAD_DOT");
        if ((canon.equals(ch) ? comp : s.shape(canon.charAt(0)).components()).contains("失") || canon.equals("失")) f.add("HAS_SHI");
        if ("METAL".equals(el) && f.contains("NEAT")) f.add("NEAT_METAL");
        if ("WOOD".equals(el) && f.contains("LIGHT")) f.add("LIGHT_WOOD");
        if (g.structure().equals("E")) f.add("ENCLOSED");
        if (g.top().equals("癶") || ch.equals("发")) f.add("TOP_BO");
        if (g.flags().contains("3")) f.add("THREE_TIERS");
        if (g.top().equals("士")) f.add("TOP_SHI");
        if (g.bottom().equals("文")) f.add("BOT_WEN");
        if (g.bottom().equals("干") || g.bottom().equals("戈")) f.add("BOT_WEAPON");
        if (comp.contains("氵")) f.add("HAS_THREE_DOTS");
        if (s.symmetric.contains(ch)) f.add("SYMMETRIC");
    }

    /** 书写状况由所选书风带来（连笔草书）时归入解读，由外应带来时归入外应。 */
    private boolean byStyle(Rule r, Shared sh) {
        return sh.defectsByStyle && r.when().test(withKey(sh.facts, "writing.defects", Set.of("CURSIVE")));
    }

    private static Map<String, Object> withKey(Map<String, Object> f, String k, Object v) {
        Map<String, Object> c = new HashMap<>(f); c.put(k, v); return c;
    }

    private Glyph glyph(char c, Shared sh, List<Entry> topicOut, List<Entry> generalOut) {
        Shape g = s.shape(c);
        boolean health = sh.topic.health();
        String ch = g.ch(), tag = sh.many ? ch : null;
        String trad = s.overrides.getOrDefault(ch, g.traditional());
        String canon = trad.isEmpty() ? ch : trad;
        int total = strokes.strokesOf(c);
        int[] col = g.columns();

        Set<String> comp = new LinkedHashSet<>();
        comp.add(ch); comp.add(canon); comp.addAll(g.components());
        if (g.structure().equals("E")) comp.add("囗"); else comp.remove("囗");
        Set<String> feat = new HashSet<>(sh.features);
        Map<String, Object> f = new HashMap<>(sh.facts);

        Map<String, Integer> cnt = new LinkedHashMap<>();
        ELEMENTS.forEach(e -> cnt.put(e, 0));
        for (int i = 0; i < col.length; i++) if (s.columns[i] != null) cnt.merge(s.columns[i].str("element"), col[i], Integer::sum);
        String el = null, basis = "字形笔画难以归类，暂不定主五行";
        Rule ev = null;
        if (sh.shape != null) {
            ev = s.byShape.get(sh.shape.code());
            el = ev.str("element");
            basis = "按所选「" + sh.shape.label() + "」字形取定";
        } else if (TRUE_CHARS.containsKey(ch)) {
            el = TRUE_CHARS.get(ch); basis = "本字就是五行之名"; ev = s.rule(TRUE_ELEMENT_NOTE);
        } else if (s.radicalElements.containsKey(g.radical())) {
            el = s.radicalElements.get(g.radical()); basis = "依部首「" + g.radical() + "」取定";
            ev = evidenceFor(el, col, comp);
        } else {
            double best = 0;
            for (String e : ELEMENTS) {
                double r = cnt.get(e) / s.average.get(e);
                if (r > best) { best = r; el = e; }
            }
            if (el != null) { basis = "与常见汉字相比，属" + name(el) + "的笔画占比最突出"; ev = evidenceFor(el, col, comp); }
        }
        String state = null;
        if (el != null) {
            f.put("stroke.dominantElement", el);
            feat.add("EL_" + el);
            for (var e : sh.wx.data().path("states").properties()) if (e.getValue().asText().equals(el)) state = e.getKey();
            String o = sh.own;
            if (o != null) f.put("stroke.relation", el.equals(o) ? "SAME" : o.equals(m.generates.get(el)) ? "GENERATES"
                    : el.equals(m.generates.get(o)) ? "DRAINS" : o.equals(m.controls.get(el)) ? "CONTROLS" : "CONTROLLED");
        }
        ElementInfo info = new ElementInfo(el, el == null ? null : name(el), basis,
                ELEMENTS.stream().map(e -> new ElementShare(e, name(e), cnt.get(e))).toList(), state,
                el == null ? null : state == null ? "原表未列" : STATES.get(state),
                el == null ? null : s.changsheng.get(el), ev == null ? null : ev.view(null, null));

        f.put("glyph.char", new MeihuaCondition.AnyOf(new HashSet<>(List.of(ch, canon))));
        f.put("glyph.components", comp);
        f.put("yong.isTrueElement", TRUE_CHARS.containsKey(ch));
        Set<String> classes = new HashSet<>();
        s.classes.forEach((k, v) -> { if (v.contains(ch) || v.contains(canon)) classes.add(k); });
        if (Set.of("木", "艸", "艹").contains(g.radical())) classes.add("PLANT");
        f.put("glyph.classes", classes);
        s.layouts.forEach((k, v) -> { if (v.contains(ch)) f.put("glyph.layout", k); });

        Set<String> forms = new HashSet<>(sh.forms);
        s.forms.forEach((k, v) -> {
            if (k.equals("CENTRAL_VERTICAL") ? v.contains(ch) || v.contains(canon) : hitOf(v, comp) != null) forms.add(k);
        });
        if (comp.contains("囗") && !feat.contains("BROKEN") && !feat.contains("INCOMPLETE")) forms.add("CLOSED_FRAME");
        GOD_FORMS.forEach((k, v) -> { if (formHit(k, comp) != null) forms.add(v); });
        f.put("stroke.forms", forms);
        if (col[N] > 0) f.put("stroke.types", Set.of("RIGHT_FALLING"));
        if (!g.top().isEmpty()) f.put("glyph.top", g.top());
        if (g.top().equals("山") || g.top().equals("土")) f.put("glyph.mountainPos", "TOP");
        else if (g.bottom().equals("山") || g.bottom().equals("土")) f.put("glyph.mountainPos", "BOTTOM");

        // 识别规则先求值
        Set<String> gods = new LinkedHashSet<>(), used = new HashSet<>();
        List<Spirit> spirits = new ArrayList<>();
        List<TrigramInfo> trigrams = new ArrayList<>();
        Rule press = null;
        for (Rule r : recognizers) {
            if (!r.when().test(f)) continue;
            if (r.output().has("sixGod")) addSpirit(spirits, gods, r.output().get("sixGod").asText(), comp);
            else if (r.paths().contains("context.direction")) { if (!health) sh.waiying.putIfAbsent(r.id(), r.view(null, null)); }
            else if (r.paths().contains("stroke.types")) press = r;
            else addTrigram(trigrams, used, r, health);
        }
        for (CeziRuleSet.Form sf : s.spiritForms) if (hitOf(sf.components(), comp) != null) addSpirit(spirits, gods, sf.rule().str("sixSpirit"), comp);
        f.put("glyph.sixGods", gods);
        if (health) spirits.clear();
        if (press != null) addTrigram(trigrams, used, press, health);

        derive(g, canon, comp, total, el, feat);
        List<Entry> more = new ArrayList<>();
        if (s.releasing()) {
            Set<String> stars = new HashSet<>();
            for (Rule r : readings) if (r.output().has("spirit") && s.released.contains(r.id()) && r.when().test(f)) stars.add(r.output().get("spirit").asText());
            f.put("glyph.spirits", stars);
            cnt.forEach((k, v) -> f.put("stroke.formCounts." + k, (long) v));
            if (col[7] == 0) feat.add("NO_HOOK");
            if (comp.contains("牛") || comp.contains("牜") || g.radical().equals("牛")) feat.add("HAS_NIU");
            if (comp.contains("竹") || comp.contains("⺮") || comp.contains("丈") || g.radical().equals("竹")) feat.add("HAS_BAMBOO");
            if (g.structure().equals("E") && (comp.contains("人") || comp.contains("亻"))) feat.add("MAN_IN_FRAME");
            if (gods.contains("BAIHU")) feat.add("GOD_BAIHU");
            if (gods.contains("XUANWU")) feat.add("GOD_XUANWU");
            if ("FIRE".equals(sh.own) && "WATER".equals(el)) feat.add("FIRE_ON_WATER");
            if (g.radical().equals("艸") || comp.contains("艹")) feat.add("HAS_GRASS");
            if (col[V] > 0) feat.add("HAS_VERTICAL");
            if (ch.equals("星")) feat.add("CHAR_STAR");
            if (comp.contains("十")) feat.add("HAS_CROSS");
        }

        List<Entry> mine = new ArrayList<>(), later = new ArrayList<>(), topical = new ArrayList<>();
        if (!health) for (Rule r : readings) {
            if (!r.when().test(f)) continue;
            if (s.released.contains(r.id())) {
                if (r.paths().contains("topic")) topical.add(r.view(tag, null));
                else if (more.size() < MAX_RELEASED) {
                    String hit = hitOf(new LinkedHashSet<>(com.foresight.output.ContentCatalog.list(r.output().path("components"))), comp);
                    more.add(r.view(tag, hit == null ? null : "含「" + hit + "」"));
                }
                continue;
            }
            if (s.releasing() && r.paths().stream().anyMatch(p -> p.startsWith("stroke.formCounts."))) continue;
            boolean byGlyph = r.paths().stream().anyMatch(p -> p.startsWith("glyph.") || p.startsWith("yong.")
                    || p.equals("stroke.dominantElement") || p.equals("stroke.relation"))
                    || (r.paths().contains("stroke.forms") && !r.when().test(sh.facts));
            Entry e = r.view(byGlyph ? tag : null, null);
            if (r.paths().stream().anyMatch(p -> OMEN_PATHS.contains(p)) || (r.paths().contains("writing.defects") && !byStyle(r, sh))) sh.waiying.putIfAbsent(byGlyph ? r.id() + ch : r.id(), e);
            else if (r.paths().contains("topic")) { if (byGlyph) topical.add(e); else sh.topical.putIfAbsent(r.id(), e); }
            else if (byGlyph) (r.paths().contains("glyph.char") ? mine : later).add(e);
            else sh.general.putIfAbsent(r.id(), e);
        }
        mine.addAll(later);
        for (Rule r : s.practice) {
            CeziRuleSet.Match mt = s.matches.get(r.id());
            if (mt == null) continue;
            boolean gen = general(r);
            if (gen ? health : !sh.topic.categories().contains(r.category())) continue;
            List<String> hit = mt.hit(feat);
            if (hit.isEmpty()) continue;
            String why = String.join("、", hit.stream().map(s.featureLabels::get).toList());
            if (gen && s.released.contains(r.id())) { more.add(r.view(tag, why)); continue; }
            if (sh.features.containsAll(hit)) (gen ? sh.general : sh.topical).putIfAbsent(r.id(), r.view(null, why));
            else (gen ? mine : topicOut).add(r.view(tag, why));
            Rule also = s.companions.get(r.id());
            if (also != null) topicOut.add(also.view(tag, why));
        }
        topicOut.addAll(topical);
        generalOut.addAll(mine.subList(0, Math.min(MAX_GENERAL, mine.size())));
        generalOut.addAll(more);

        List<Entry> gr = new ArrayList<>(), ri = new ArrayList<>();
        if (!health) {
            Set<Rule> found = new LinkedHashSet<>(s.byGlyph.getOrDefault(canon, List.of()));
            found.addAll(s.byGlyph.getOrDefault(ch, List.of()));
            for (Rule r : found) gr.add(r.view(tag, null));
            for (var e : s.radicalMatch.entrySet()) {
                if (ri.size() >= 3) break;
                String only = e.getValue().iterator().next();
                if (only.equals("l") || only.equals("r")) {
                    if (g.flags().contains(only)) ri.add(s.rule(e.getKey()).view(tag, only.equals("l") ? "阝在左" : "阝在右"));
                    continue;
                }
                String hit = hitOf(e.getValue(), g.components());
                if ("冫".equals(hit) && (g.parts().isEmpty() || !g.parts().get(0).equals("冫"))) hit = null;
                if (hit != null) ri.add(s.rule(e.getKey()).view(tag, "含「" + hit + "」"));
            }
        }
        return new Glyph(ch, canon.equals(ch) ? null : canon, total, g.radical(), STRUCT_CODE.get(g.structure()),
                STRUCT_NAME.get(g.structure()), g.parts(), info, List.copyOf(trigrams), numberTrigram(total, health), List.copyOf(spirits), gr, ri);
    }
}
