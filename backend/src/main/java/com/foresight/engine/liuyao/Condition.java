package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.engine.liuyao.Board.Line;

import java.util.*;

/** 归一化后的触发条件。命中时返回命中爻位（可为空表），未命中返回 null。 */
sealed interface Condition {
    List<Integer> match(Analysis a);

    record Leaf(String field, String op, Object value) {
        boolean test(Map<String, Object> f) {
            Object v = f.get(field);
            if (v == LiuyaoLoader.ANY) return true;
            if (v instanceof Collection<?> c) {
                return switch (op) {
                    case "eq", "contains" -> c.contains(value);
                    case "ne" -> !c.contains(value);
                    case "in" -> c.stream().anyMatch(((List<?>) value)::contains);
                    default -> false;
                };
            }
            if (v == null) return op.equals("ne");
            return switch (op) {
                case "eq" -> v.equals(value);
                case "ne" -> !v.equals(value);
                case "in" -> ((List<?>) value).contains(v);
                case "gte" -> v instanceof Integer i && i >= (Integer) value;
                default -> false;
            };
        }
    }

    /** 核心规则与 Group A 的结构化条件。 */
    record Structured(boolean perLine, boolean focused, List<Leaf> leaves) implements Condition {
        boolean test(Map<String, Object> f) {
            for (Leaf l : leaves) if (!l.test(f)) return false;
            return true;
        }
        public List<Integer> match(Analysis a) {
            if (!perLine) return test(a.g) ? List.of() : null;
            List<Integer> out = new ArrayList<>();
            a.lines.forEach((x, f) -> { if ((!focused || x == a.y || x == a.s) && a.relevant(x) && test(f)) out.add(x.pos); });
            return out.isEmpty() ? null : out;
        }
    }

    /** 由 engine-map.json 转写的条件。 */
    record Mapped(List<List<String>> clauses) implements Condition {
        public List<Integer> match(Analysis a) {
            // 同一主体在各子句中须由同一爻满足
            Map<String, List<Line>> bound = new LinkedHashMap<>();
            for (List<String> c : clauses) {
                if (c.size() == 1 && c.get(0).contains(".")) {
                    String t = c.get(0);
                    boolean neg = t.startsWith("!");
                    String[] p = (neg ? t.substring(1) : t).split("\\.");
                    List<Line> cur = bound.getOrDefault(p[0], a.subjects.get(p[0]));
                    List<Line> next = cur.stream().filter(x -> a.attr(x, p[1]) != neg).toList();
                    if (next.isEmpty()) return null;
                    bound.put(p[0], next);
                    continue;
                }
                String subj = null;
                boolean same = true;
                for (String t : c) {
                    if (!t.contains(".")) { same = false; break; }
                    String k = t.substring(0, t.indexOf('.'));
                    if (subj != null && !subj.equals(k)) { same = false; break; }
                    subj = k;
                }
                if (same) {
                    List<Line> cur = bound.getOrDefault(subj, a.subjects.get(subj));
                    List<Line> next = cur.stream().filter(x -> c.stream().anyMatch(t -> a.attr(x, t.substring(t.indexOf('.') + 1)))).toList();
                    if (next.isEmpty()) return null;
                    bound.put(subj, next);
                    continue;
                }
                boolean ok = false;
                for (String t : c) {
                    if (t.contains(".")) {
                        String[] p = t.split("\\.");
                        for (Line x : a.subjects.get(p[0])) if (a.attr(x, p[1])) { ok = true; break; }
                    } else if (fact(a, t)) ok = true;
                    if (ok) break;
                }
                if (!ok) return null;
            }
            return bound.values().stream().flatMap(List::stream).map(x -> x.pos).distinct().sorted().toList();
        }

        private static boolean fact(Analysis a, String t) {
            if (t.startsWith("q:")) return a.ctx.question() != null && a.ctx.question().contains(t.substring(2));
            if (t.startsWith("t:")) return a.ctx.topic().equals(t.substring(2));
            return a.flags.contains(t);
        }
    }

    private static Object val(JsonNode n) {
        if (n.isArray()) { List<Object> l = new ArrayList<>(); n.forEach(x -> l.add(val(x))); return List.copyOf(l); }
        if (n.isBoolean()) return n.asBoolean();
        if (n.isInt()) return n.asInt();
        return n.asText();
    }

    /** 过于宽泛的逐爻通则只在用神与世爻上提示。 */
    static Structured structured(JsonNode w, Set<String> fields, boolean broad) {
        String scope = w.path("scope").asText();
        if (!scope.equals("yao") && !scope.equals("gua")) throw new IllegalArgumentException("scope 无效 " + scope);
        if (!"all".equals(w.path("match").asText())) throw new IllegalArgumentException("match 无效");
        List<Leaf> ls = new ArrayList<>();
        for (JsonNode c : w.path("conditions")) {
            String f = c.path("field").asText(), op = c.path("op").asText();
            if (!fields.contains(f)) throw new IllegalArgumentException("未定义字段 " + f);
            if (!Set.of("eq", "ne", "in", "contains", "gte").contains(op) || !c.has("value")) throw new IllegalArgumentException("条件无效 " + c);
            ls.add(new Leaf(f, op, val(c.get("value"))));
        }
        if (ls.isEmpty()) throw new IllegalArgumentException("条件为空");
        return new Structured(scope.equals("yao"), broad, List.copyOf(ls));
    }

    static Mapped mapped(String expr) {
        List<List<String>> out = new ArrayList<>();
        for (String c : expr.trim().split("\\s+")) {
            List<String> alts = new ArrayList<>();
            String prefix = "";
            for (String t : c.split("\\|")) {
                if (t.startsWith("q:") || t.startsWith("t:")) { prefix = t.substring(0, 2); alts.add(t); continue; }
                if (t.contains(".")) {
                    prefix = "";
                    String[] p = t.replace("!", "").split("\\.");
                    if (p.length != 2 || !Analysis.SUBJECTS.contains(p[0]) || !Analysis.ATTRS.contains(p[1])) throw new IllegalArgumentException(t);
                    alts.add(t);
                    continue;
                }
                if (prefix.isEmpty() && !Analysis.FLAGS.contains(t)) throw new IllegalArgumentException(t);
                alts.add(prefix + t);
            }
            out.add(List.copyOf(alts));
        }
        return new Mapped(List.copyOf(out));
    }
}
