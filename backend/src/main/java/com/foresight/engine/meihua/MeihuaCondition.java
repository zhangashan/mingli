package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;

/** 规则条件：all / any / not 与 path / op / value。路径缺失时比较结果为 false。 */
public final class MeihuaCondition {
    static final Set<String> OPS = Set.of("eq", "ne", "in", "notIn", "gt", "gte", "lt", "lte", "exists", "contains");

    private final String kind;
    private final List<MeihuaCondition> children;
    private final String path;
    private final String op;
    private final Object value;

    private MeihuaCondition(String kind, List<MeihuaCondition> children, String path, String op, Object value) {
        this.kind = kind; this.children = children; this.path = path; this.op = op; this.value = value;
    }

    static MeihuaCondition parse(JsonNode n, Set<String> knownPaths) {
        if (n == null || !n.isObject() || n.isEmpty()) throw new IllegalArgumentException("条件为空或格式无效");
        for (String k : List.of("all", "any")) {
            if (n.has(k)) {
                JsonNode arr = n.get(k);
                if (!arr.isArray() || arr.isEmpty()) throw new IllegalArgumentException(k + " 条件为空");
                List<MeihuaCondition> l = new ArrayList<>();
                arr.forEach(c -> l.add(parse(c, knownPaths)));
                return new MeihuaCondition(k, List.copyOf(l), null, null, null);
            }
        }
        if (n.has("not")) return new MeihuaCondition("not", List.of(parse(n.get("not"), knownPaths)), null, null, null);
        String path = n.path("path").asText("");
        String op = n.path("op").asText("");
        if (!knownPaths.contains(path)) throw new IllegalArgumentException("未知条件路径 " + path);
        if (!OPS.contains(op)) throw new IllegalArgumentException("未知条件操作符 " + op);
        Object v = n.has("value") && !n.get("value").isNull() ? value(n.get("value")) : null;
        if (!op.equals("exists") && v == null) throw new IllegalArgumentException(path + " 缺少条件值");
        if ((op.equals("in") || op.equals("notIn")) && !(v instanceof List)) throw new IllegalArgumentException(path + " 的条件值应为数组");
        if (Set.of("gt", "gte", "lt", "lte").contains(op) && !(v instanceof Long)) throw new IllegalArgumentException(path + " 的条件值应为数字");
        return new MeihuaCondition("leaf", List.of(), path, op, v);
    }

    private static Object value(JsonNode v) {
        if (v.isArray()) { List<Object> l = new ArrayList<>(); v.forEach(x -> l.add(value(x))); return List.copyOf(l); }
        if (v.isBoolean()) return v.booleanValue();
        if (v.isIntegralNumber()) return v.longValue();
        if (v.isTextual()) return v.textValue();
        throw new IllegalArgumentException("条件值类型无效");
    }

    /** 是否存在正向依赖的路径。 */
    void collectPaths(Set<String> out) {
        if (path != null) out.add(path);
        children.forEach(c -> c.collectPaths(out));
    }

    boolean usesLeaf(String p, String o) {
        if (path != null) return path.equals(p) && op.equals(o);
        return children.stream().anyMatch(c -> c.usesLeaf(p, o));
    }

    /** 单条规则可命中同一路径的多个取值（如外应同时有方位与颜色）。 */
    record AnyOf(Set<String> values) {}

    public boolean test(Map<String, Object> f) {
        switch (kind) {
            case "all": return children.stream().allMatch(c -> c.test(f));
            case "any": return children.stream().anyMatch(c -> c.test(f));
            case "not": return !children.get(0).test(f);
            default: break;
        }
        Object a = f.get(path);
        if (op.equals("exists")) return (a != null) != Boolean.FALSE.equals(value);
        if (a == null) return false;
        if (a instanceof AnyOf any) {
            return switch (op) {
                case "eq" -> any.values().contains(value);
                case "ne" -> !any.values().contains(value);
                case "in" -> ((List<?>) value).stream().anyMatch(any.values()::contains);
                case "notIn" -> ((List<?>) value).stream().noneMatch(any.values()::contains);
                default -> false;
            };
        }
        if (a instanceof Integer i) a = i.longValue();
        return switch (op) {
            case "eq" -> a.equals(value);
            case "ne" -> !a.equals(value);
            case "in" -> ((List<?>) value).contains(a);
            case "notIn" -> !((List<?>) value).contains(a);
            case "contains" -> a instanceof Collection<?> c ? c.contains(value) : a instanceof String s && s.contains(String.valueOf(value));
            case "gt" -> a instanceof Long x && x > (Long) value;
            case "gte" -> a instanceof Long x && x >= (Long) value;
            case "lt" -> a instanceof Long x && x < (Long) value;
            case "lte" -> a instanceof Long x && x <= (Long) value;
            default -> false;
        };
    }
}
