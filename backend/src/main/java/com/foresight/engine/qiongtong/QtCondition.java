package com.foresight.engine.qiongtong;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;

import static com.foresight.engine.qiongtong.QtTables.*;

/** when 条件：加载时校验并编译，求值时同一对象内各字段为 AND。 */
public final class QtCondition {
    static final Set<String> STEM_KEYS = Set.of("stemsPresent", "stemsRevealed", "stemsHidden", "stemsAbsent", "stemsNotRevealed",
            "anyRevealed", "anyPresent", "hasRoot", "noRoot", "luckStems", "yearStem", "monthStem", "hourStem");
    static final Set<String> BRANCH_KEYS = Set.of("branchesPresent", "branchesAbsent", "anyBranch", "luckBranches", "dayBranch", "hourBranch");
    static final Set<String> ELEM_KEYS = Set.of("elementExcess", "elementPresent", "elementAbsent", "luckElements");
    static final Set<String> COUNT_KEYS = Set.of("stemMin", "stemMax");
    static final Set<String> LUCK_KEYS = Set.of("luckStems", "luckBranches", "luckElements");

    @FunctionalInterface
    private interface Test { boolean test(QtChart c, String luck); }

    private final List<Test> tests;

    private QtCondition(List<Test> tests) { this.tests = tests; }

    public boolean eval(QtChart c) { return eval(c, null); }

    public boolean eval(QtChart c, String luck) {
        for (Test t : tests) if (!t.test(c, luck)) return false;
        return true;
    }

    /** 校验并编译；used 收集出现过的字段名。非法时抛 IllegalArgumentException。 */
    public static QtCondition compile(JsonNode w, String monthBranch, Set<String> used) {
        if (w == null || !w.isObject() || w.isEmpty()) throw bad("when 不是非空对象");
        List<Test> tests = new ArrayList<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = w.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> e = it.next();
            String k = e.getKey();
            JsonNode v = e.getValue();
            used.add(k);
            tests.add(field(k, v, monthBranch, used));
        }
        satisfiable(w, monthBranch);
        return new QtCondition(List.copyOf(tests));
    }

    private static Test field(String k, JsonNode v, String monthBranch, Set<String> used) {
        switch (k) {
            case "any" -> {
                if (!v.isArray() || v.size() < 2) throw bad("any 至少两项");
                List<QtCondition> subs = new ArrayList<>();
                for (JsonNode x : v) subs.add(compile(x, monthBranch, used));
                return (c, l) -> subs.stream().anyMatch(s -> s.eval(c, l));
            }
            case "not" -> {
                QtCondition sub = compile(v, monthBranch, used);
                return (c, l) -> !sub.eval(c, l);
            }
            case "dayMasterStrong" -> {
                if (!v.isBoolean() || !v.booleanValue()) throw bad(k + " 只能为 true");
                return (c, l) -> "STRONG".equals(c.strength) || "VERY_STRONG".equals(c.strength);
            }
            case "dayMasterWeak" -> {
                if (!v.isBoolean() || !v.booleanValue()) throw bad(k + " 只能为 true");
                return (c, l) -> "WEAK".equals(c.strength) || "VERY_WEAK".equals(c.strength);
            }
            case "monthHalf" -> {
                String h = v.isTextual() ? v.asText() : null;
                if (!"EARLY".equals(h) && !"LATE".equals(h)) throw bad("monthHalf 非法");
                return (c, l) -> h.equals(c.monthHalf);
            }
            case "stemMin", "stemMax" -> {
                if (!v.isObject() || v.isEmpty()) throw bad(k + " 应为非空对象");
                Map<String, Integer> m = new LinkedHashMap<>();
                v.fields().forEachRemaining(x -> {
                    if (!isGan(x.getKey()) || !x.getValue().isInt() || x.getValue().intValue() < 0 || x.getValue().intValue() > 3)
                        throw bad(k + " 非法 " + x.getKey());
                    m.put(x.getKey(), x.getValue().intValue());
                });
                boolean min = k.equals("stemMin");
                return (c, l) -> m.entrySet().stream().allMatch(x -> min ? c.count(x.getKey()) >= x.getValue() : c.count(x.getKey()) <= x.getValue());
            }
            case "branchRelation" -> {
                if (!v.isArray() || v.isEmpty()) throw bad("branchRelation 应为非空数组");
                List<String[]> pairs = new ArrayList<>();
                for (JsonNode r : v) {
                    String type = r.path("type").asText(null), pair = r.path("pair").asText(null);
                    if (!r.isObject() || type == null || pair == null || !RELATIONS.containsKey(type) || !RELATIONS.get(type).contains(pair))
                        throw bad("branchRelation 非法 " + r);
                    pairs.add(new String[]{pair.substring(0, 1), pair.substring(1)});
                }
                return (c, l) -> pairs.stream().allMatch(p -> p[0].equals(p[1])
                        ? Collections.frequency(c.branches, p[0]) >= 2
                        : c.branches.contains(p[0]) && c.branches.contains(p[1]));
            }
            default -> {}
        }
        boolean known = STEM_KEYS.contains(k) || BRANCH_KEYS.contains(k) || ELEM_KEYS.contains(k)
                || k.equals("branchCombo") || k.equals("stemCombine") || k.equals("stemsApart");
        if (!known) throw bad("未知条件字段 " + k);
        if (!v.isArray() || v.isEmpty()) throw bad(k + " 应为非空无重复数组");
        List<String> xs = new ArrayList<>();
        for (JsonNode n : v) {
            if (!n.isTextual()) throw bad(k + " 非法值 " + n);
            String x = n.asText();
            if (xs.contains(x)) throw bad(k + " 应为非空无重复数组");
            if (STEM_KEYS.contains(k) && !isGan(x)) throw bad(k + " 非法天干 " + x);
            if (BRANCH_KEYS.contains(k) && !isZhi(x)) throw bad(k + " 非法地支 " + x);
            if (ELEM_KEYS.contains(k) && !ELEMENTS.contains(x)) throw bad(k + " 非法五行 " + x);
            if (k.equals("branchCombo") && !COMBOS.containsKey(x)) throw bad("branchCombo 非法 " + x);
            if (k.equals("stemCombine") && !HE.contains(x)) throw bad("stemCombine 非法 " + x);
            if (k.equals("stemsApart") && (x.length() != 2 || !isGan(x.substring(0, 1)) || !isGan(x.substring(1)))) throw bad("stemsApart 非法 " + x);
            xs.add(x);
        }
        List<String> a = List.copyOf(xs);
        return switch (k) {
            case "stemsRevealed" -> (c, l) -> a.stream().allMatch(c::revealed);
            case "stemsNotRevealed" -> (c, l) -> a.stream().noneMatch(c::revealed);
            case "anyRevealed" -> (c, l) -> a.stream().anyMatch(c::revealed);
            case "stemsPresent" -> (c, l) -> a.stream().allMatch(c::present);
            case "anyPresent" -> (c, l) -> a.stream().anyMatch(c::present);
            case "stemsHidden" -> (c, l) -> a.stream().allMatch(g -> c.hidden.contains(g) && !c.revealed(g));
            case "stemsAbsent" -> (c, l) -> a.stream().noneMatch(c::present);
            case "hasRoot" -> (c, l) -> a.stream().allMatch(c::rooted);
            case "noRoot" -> (c, l) -> a.stream().noneMatch(c::rooted);
            case "branchesPresent" -> (c, l) -> c.branches.containsAll(a);
            case "branchesAbsent" -> (c, l) -> a.stream().noneMatch(c.branches::contains);
            case "anyBranch" -> (c, l) -> a.stream().anyMatch(c.branches::contains);
            case "branchCombo" -> (c, l) -> a.stream().allMatch(c::combo);
            case "elementPresent" -> (c, l) -> a.stream().allMatch(e -> c.elementCount(e) > 0);
            case "elementAbsent" -> (c, l) -> a.stream().allMatch(e -> c.elementCount(e) == 0);
            case "elementExcess" -> (c, l) -> a.stream().allMatch(e -> c.elementCount(e) >= 3 || c.combo(COMBO_OF.get(e)));
            case "stemCombine" -> (c, l) -> a.stream().allMatch(p -> c.anyStem(p.substring(0, 1)) && c.anyStem(p.substring(1)));
            case "stemsApart" -> (c, l) -> a.stream().allMatch(p -> apart(c, p.substring(0, 1), p.substring(1)));
            case "yearStem" -> (c, l) -> a.contains(c.gan[0]);
            case "monthStem" -> (c, l) -> a.contains(c.gan[1]);
            case "hourStem" -> (c, l) -> c.gan[3] != null && a.contains(c.gan[3]);
            case "dayBranch" -> (c, l) -> a.contains(c.zhi[2]);
            case "hourBranch" -> (c, l) -> c.zhi[3] != null && a.contains(c.zhi[3]);
            case "luckStems" -> (c, l) -> l != null && a.contains(l.substring(0, 1));
            case "luckBranches" -> (c, l) -> l != null && a.contains(l.substring(1));
            case "luckElements" -> (c, l) -> l != null && (a.contains(element(l.substring(0, 1))) || a.contains(element(mainStem(l.substring(1)))));
            default -> throw bad("未知条件字段 " + k);
        };
    }

    private static boolean apart(QtChart c, String x, String y) {
        List<Integer> a = c.revealedAt(x), b = c.revealedAt(y);
        if (a.isEmpty() || b.isEmpty()) return false;
        for (int i : a) for (int j : b) if (Math.abs(i - j) <= 1) return false;
        return true;
    }

    static List<String> list(JsonNode w, String k) {
        List<String> out = new ArrayList<>();
        JsonNode n = w.get(k);
        if (n != null && n.isArray()) n.forEach(x -> out.add(x.asText()));
        return out;
    }

    static Map<String, Integer> counts(JsonNode w, String k) {
        Map<String, Integer> out = new LinkedHashMap<>();
        JsonNode n = w.get(k);
        if (n != null && n.isObject()) n.fields().forEachRemaining(e -> out.put(e.getKey(), e.getValue().asInt()));
        return out;
    }

    private static void satisfiable(JsonNode w, String monthBranch) {
        List<String> mh = HIDDEN.get(monthBranch);
        for (String g : list(w, "stemsAbsent")) if (mh.contains(g)) throw bad("stemsAbsent " + g + " 与月支藏干冲突");
        for (String g : list(w, "noRoot"))
            if (mh.stream().anyMatch(h -> element(h).equals(element(g)))) throw bad("noRoot " + g + " 与月支冲突");
        if (list(w, "elementAbsent").contains(element(mh.get(0)))) throw bad("elementAbsent 与月支冲突");
        if (list(w, "branchesAbsent").contains(monthBranch)) throw bad("branchesAbsent 含月支");
        Set<String> rv = new HashSet<>(list(w, "stemsRevealed"));
        for (String k : List.of("stemsNotRevealed", "stemsHidden", "stemsAbsent"))
            if (list(w, k).stream().anyMatch(rv::contains)) throw bad("stemsRevealed 与 " + k + " 冲突");
        int need = rv.size();
        for (var e : counts(w, "stemMin").entrySet()) need += e.getValue() - (rv.contains(e.getKey()) ? 1 : 0);
        List<String> anyR = list(w, "anyRevealed");
        if (!anyR.isEmpty() && anyR.stream().noneMatch(rv::contains)) need++;
        if (need > 3) throw bad("所需透干数超过 3");
        if (w.has("dayMasterStrong") && w.has("dayMasterWeak")) throw bad("强弱条件冲突");
    }

    /** 透干条件在五虎遁、五鼠遁下是否可能成立。 */
    static boolean feasible(String dayStem, String monthBranch, JsonNode w) {
        int di = GAN.indexOf(dayStem), mi = MONTHS.indexOf(monthBranch);
        Set<String> hours = new LinkedHashSet<>();
        for (int h = 0; h < 12; h++) hours.add(GAN.get(((di % 5) * 2 + h) % 10));
        for (int y = 0; y < 10; y++) {
            String ms = GAN.get(((y % 5) * 2 + 2 + mi) % 10);
            for (String h : hours) if (stemOk(w, List.of(GAN.get(y), ms, h))) return true;
        }
        return false;
    }

    private static boolean stemOk(JsonNode w, List<String> r) {
        if (!r.containsAll(list(w, "stemsRevealed"))) return false;
        for (String k : List.of("stemsNotRevealed", "stemsHidden", "stemsAbsent"))
            if (list(w, k).stream().anyMatch(r::contains)) return false;
        if (w.has("anyRevealed") && list(w, "anyRevealed").stream().noneMatch(r::contains)) return false;
        for (var e : counts(w, "stemMin").entrySet()) if (Collections.frequency(r, e.getKey()) < e.getValue()) return false;
        for (var e : counts(w, "stemMax").entrySet()) if (Collections.frequency(r, e.getKey()) > e.getValue()) return false;
        String[] ks = {"yearStem", "monthStem", "hourStem"};
        for (int i = 0; i < 3; i++) if (w.has(ks[i]) && !list(w, ks[i]).contains(r.get(i))) return false;
        if (w.has("any")) {
            for (JsonNode x : w.get("any")) if (stemOk(x, r)) return true;
            return false;
        }
        return true;
    }

    private static IllegalArgumentException bad(String m) { return new IllegalArgumentException(m); }
}
