package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Chart.RelationInfo;
import com.foresight.engine.feature.ChartFeatures;

import java.util.*;

public final class ConditionEvaluator {
    public static final Set<String> OPS = Set.of("eq", "ne", "in", "notIn", "gt", "gte", "lt", "lte", "exists", "contains");
    public static final Set<String> RELATIONS = Set.of("HE", "LIUHE", "SANHE", "SANHUI", "CHONG", "XING", "HAI");

    private ConditionEvaluator() {}

    public static void validate(JsonNode c, String ruleId) {
        if (c == null || !c.isObject()) throw new IllegalArgumentException("条件必须是对象");
        Iterator<String> names = c.fieldNames();
        Set<String> keys = new HashSet<>();
        names.forEachRemaining(keys::add);
        if (keys.equals(Set.of("all")) || keys.equals(Set.of("any"))) {
            JsonNode arr = c.has("all") ? c.get("all") : c.get("any");
            if (!arr.isArray() || arr.isEmpty()) throw new IllegalArgumentException("all/any 必须是非空数组");
            arr.forEach(x -> validate(x, ruleId));
        } else if (keys.equals(Set.of("not"))) {
            validate(c.get("not"), ruleId);
        } else if (keys.equals(Set.of("relation"))) {
            JsonNode r = c.get("relation");
            if (!r.isObject() || !RELATIONS.contains(r.path("type").asText())) throw new IllegalArgumentException("relation.type 无效");
        } else if (keys.contains("path") && keys.contains("op") && Set.of("path", "op", "value").containsAll(keys)) {
            String op = c.get("op").asText();
            if (!OPS.contains(op)) throw new IllegalArgumentException("未知操作符 " + op);
            if (!op.equals("exists") && !c.has("value")) throw new IllegalArgumentException("缺少 value");
            if ((op.equals("in") || op.equals("notIn")) && !c.get("value").isArray()) throw new IllegalArgumentException(op + " 需要数组");
        } else {
            throw new IllegalArgumentException("不支持的条件结构 " + keys);
        }
    }

    public static boolean eval(JsonNode c, ChartFeatures f, List<String> evidence) {
        if (c.has("all")) {
            List<String> local = new ArrayList<>();
            for (JsonNode x : c.get("all")) if (!eval(x, f, local)) return false;
            evidence.addAll(local);
            return true;
        }
        if (c.has("any")) {
            boolean hit = false;
            for (JsonNode x : c.get("any")) {
                List<String> local = new ArrayList<>();
                if (eval(x, f, local)) {
                    hit = true;
                    evidence.addAll(local.isEmpty() ? List.of(describe(x, f)) : local);
                }
            }
            return hit;
        }
        if (c.has("not")) return !eval(c.get("not"), f, new ArrayList<>());
        if (c.has("relation")) {
            JsonNode r = c.get("relation");
            String type = r.get("type").asText();
            String pos = r.path("position").asText(null);
            boolean unresolved = r.path("unresolvedOnly").asBoolean(false);
            String base = pos == null ? null : pos.replaceAll("(Gan|Zhi)$", "");
            for (RelationInfo rel : f.relations()) {
                if (!rel.type().equals(type)) continue;
                if (unresolved && rel.resolved()) continue;
                if (pos != null && pos.endsWith("Gan") != type.equals("HE")) continue;
                if (base == null || rel.positions().contains(base)) return true;
            }
            return false;
        }
        Object v = f.get(c.get("path").asText());
        String op = c.get("op").asText();
        if (op.equals("exists")) return v != null;
        if (v == null) return false;
        JsonNode e = c.get("value");
        return switch (op) {
            case "eq" -> same(v, e);
            case "ne" -> !same(v, e);
            case "in" -> inList(v, e);
            case "notIn" -> !inList(v, e);
            case "gt" -> cmp(v, e) != null && cmp(v, e) > 0;
            case "gte" -> cmp(v, e) != null && cmp(v, e) >= 0;
            case "lt" -> cmp(v, e) != null && cmp(v, e) < 0;
            case "lte" -> cmp(v, e) != null && cmp(v, e) <= 0;
            case "contains" -> v instanceof Collection<?> col && col.stream().anyMatch(x -> same(x, e));
            default -> false;
        };
    }

    private static boolean inList(Object v, JsonNode arr) {
        for (JsonNode x : arr) if (same(v, x)) return true;
        return false;
    }

    private static Integer cmp(Object v, JsonNode e) {
        if (!(v instanceof Number n) || !e.isNumber()) return null;
        return Double.compare(n.doubleValue(), e.asDouble());
    }

    private static boolean same(Object v, JsonNode e) {
        if (e == null || e.isNull()) return v == null;
        if (v instanceof Number n && e.isNumber()) return n.doubleValue() == e.asDouble();
        if (v instanceof Boolean b && e.isBoolean()) return b == e.asBoolean();
        if (v instanceof String s && e.isTextual()) return s.equals(e.asText());
        return false;
    }

    private static final Map<String, String> POS_NAME = Map.of("year", "年", "month", "月", "day", "日", "hour", "时");
    private static final Map<String, String> REL_NAME = Map.of("HE", "合", "LIUHE", "六合", "SANHE", "三合", "SANHUI", "三会", "CHONG", "冲", "XING", "刑", "HAI", "害");

    private static final Map<String, String> LABEL = Map.ofEntries(
            Map.entry("pattern", "格局"), Map.entry("rel", "刑冲会合"), Map.entry("layout", "干支位置"),
            Map.entry("usefulGod", "用神"), Map.entry("xiangShen", "相神"), Map.entry("image", "形象"),
            Map.entry("palaces", "宫位"), Map.entry("kin", "六亲"), Map.entry("climateInfo", "调候"),
            Map.entry("strength", "强弱"), Map.entry("elements", "五行"), Map.entry("stems", "天干"),
            Map.entry("harmful", "忌神"), Map.entry("sanming", "三命通会"));

    private static final Map<String, String> ELEMENT_NAME = Map.of("WOOD", "木", "FIRE", "火", "EARTH", "土", "METAL", "金", "WATER", "水");
    private static final Map<String, String> NAYIN_REL_NAME = Map.of("SAME", "与年命同类", "GENERATES_YEAR", "生年命",
            "GENERATED_BY_YEAR", "为年命所生", "CONTROLS_YEAR", "克年命", "CONTROLLED_BY_YEAR", "为年命所克");
    private static final Map<String, String> SANMING_FLAG = Map.ofEntries(
            Map.entry("same.monthDayStem", "月干与日干相同"), Map.entry("same.dayHourBranch", "日支与时支相同"),
            Map.entry("same.allStems", "四天干相同"), Map.entry("same.allBranches", "四地支相同"),
            Map.entry("foodSameNest", "时支同于年支且时干为年干食神"),
            Map.entry("year.fuYinDay", "流年伏吟日柱"), Map.entry("year.fanYinDay", "流年反吟日柱"));

    private static String el(Object e) { return ELEMENT_NAME.getOrDefault(String.valueOf(e), String.valueOf(e)); }

    /** 《三命通会》扩展特征的中文说明。 */
    private static String describeSanming(String path, JsonNode c, Object v) {
        String k = path.substring("sanming.".length());
        String[] p = k.split("\\.");
        String last = p[p.length - 1];
        String flag = SANMING_FLAG.get(k);
        if (v == null) return "三命通会" + (flag == null ? "" : flag) + "条件未成立";
        if (flag != null) return Boolean.TRUE.equals(v) ? flag : flag + "不成立";
        switch (p[0]) {
            case "dayHour": {
                String[] s = v.toString().split("-");
                return s.length == 2 ? s[0] + "日" + s[1] + "时" : "日时组合" + v;
            }
            case "stemHour": {
                String[] s = v.toString().split("-");
                return s.length == 2 ? s[0] + "日" + s[1] + "时" : "日干时柱" + v;
            }
            case "pillar":
                if (last.equals("hourStemElement")) return "时干属" + el(v);
                if (last.endsWith("Zhi")) return POS_NAME.getOrDefault(last.substring(0, last.length() - 3), "") + "支为" + v;
                return POS_NAME.getOrDefault(last, "") + "柱为" + v;
            case "nayin":
                if (p.length == 3 && p[1].equals("otherCount")) return "月日时柱纳音属" + el(last) + "者" + v + "处";
                if (p.length == 3 && p[1].equals("relation")) return POS_NAME.getOrDefault(last, "") + "柱纳音" + NAYIN_REL_NAME.getOrDefault(v.toString(), v.toString());
                if (last.endsWith("Element")) return POS_NAME.getOrDefault(last.substring(0, last.length() - 7), "") + "柱纳音属" + el(v);
                return POS_NAME.getOrDefault(last, "") + "柱纳音" + v;
            case "otherPillars":
                return "月日时柱见" + c.path("value").asText(v.toString());
            case "count": return "八字中" + last + "见" + v + "处";
            case "stemGod", "stemGroup": return "天干见" + last + v + "处";
            case "branchFrame": return "地支成" + el(v) + "局";
            case "branchElement": return "地支属" + el(last) + "者" + v + "处";
            case "charElement": return "八字中" + el(last) + "见" + v + "处";
            case "pureBranches": return "地支" + v + "纯全";
            default: return "三命通会条件成立";
        }
    }

    public static String describe(JsonNode c, ChartFeatures f) {
        if (c.has("relation")) {
            JsonNode r = c.get("relation");
            String pos = r.path("position").asText("");
            String base = pos.replaceAll("(Gan|Zhi)$", "");
            String where = POS_NAME.getOrDefault(base, "原局") + (pos.endsWith("Gan") ? "干" : "支");
            return where + "逢" + REL_NAME.get(r.get("type").asText());
        }
        if (!c.has("path")) return "相关条件成立";
        String[] p = c.get("path").asText().split("\\.");
        String last = p[p.length - 1];
        if (p[0].equals("sanming") && p.length > 1) {
            String path = c.get("path").asText();
            return describeSanming(path, c, f.get(path));
        }
        if (p[0].equals("luck")) return "大运";
        if (p[0].equals("year")) return "流年";
        if ((p[0].equals("tenGods") || p[0].equals("groups")) && p.length == 3) {
            return switch (last) {
                case "transparent", "active" -> Boolean.TRUE.equals(f.get(c.get("path").asText())) ? "天干透" + p[1] : "天干不透" + p[1];
                case "rooted" -> p[1] + "通根";
                case "count" -> p[1] + "见" + f.get(c.get("path").asText()) + "处";
                default -> p[1];
            };
        }
        if (p[0].equals("pillars") && p.length == 3) {
            String base = p[1].replaceAll("(Gan|Zhi)$", "");
            String where = POS_NAME.getOrDefault(base, "") + (p[1].endsWith("Gan") ? "干" : "支");
            return switch (last) { case "clashed" -> where + "逢冲"; case "punished" -> where + "逢刑"; default -> where; };
        }
        Object v = f.get(c.get("path").asText());
        if (v instanceof Boolean b) {
            String label = LABEL.getOrDefault(p[0], "原局");
            return label + (b ? "条件成立" : "条件不成立");
        }
        if (v instanceof Number && p[0].equals("elements") && p.length == 3) return "五行力量";
        return v == null ? "原局" : String.valueOf(v);
    }
}
