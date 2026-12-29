package com.foresight.engine.meihua;

import com.foresight.exception.ApiException;

import java.util.*;

import static com.foresight.engine.meihua.MeihuaRuleSet.*;

/** 把请求中的代码或中文别名规范为规则库代码。空白视为未提供。 */
final class MeihuaInputs {
    private MeihuaInputs() {}

    private static Map<String, String> table(String... rows) {
        Map<String, String> m = new HashMap<>();
        for (String row : rows) {
            String[] a = row.split(" ");
            for (String x : a) m.put(x, a[0]);
        }
        return m;
    }

    private static final Map<String, String> DIRECTIONS = table(
            "N NORTH 北 正北 北方", "NE NORTHEAST 东北 东北方", "E EAST 东 正东 东方", "SE SOUTHEAST 东南 东南方",
            "S SOUTH 南 正南 南方", "SW SOUTHWEST 西南 西南方", "W WEST 西 正西 西方", "NW NORTHWEST 西北 西北方");
    private static final Map<String, String> EXTERNAL_DIRECTIONS = new HashMap<>(DIRECTIONS);
    static {
        EXTERNAL_DIRECTIONS.putAll(table("APPROACHING TOWARD COMING 来 向 相向 迎面", "LEAVING AWAY GOING 去 背 相背 离去"));
    }
    private static final Map<String, String> POSTURES = table(
            "WALKING WALK 行 行走 步行", "RUNNING RUN 走 跑 奔跑 疾走", "STANDING STAND 立 站 站立",
            "SITTING SIT 坐 静坐", "LYING LIE 卧 躺");
    private static final Map<String, String> COLORS = table(
            "GREEN CYAN 青 绿 碧 青色 绿色 碧色 青绿 青绿色", "RED PURPLE 红 赤 紫 红色 赤色 紫色 红紫",
            "YELLOW 黄 黄色", "WHITE 白 白色", "BLACK 黑 黑色");
    static final Map<String, String> COLOR_ELEMENT = Map.of("GREEN", "WOOD", "RED", "FIRE", "YELLOW", "EARTH", "WHITE", "METAL", "BLACK", "WATER");
    static final Map<String, String> CORE_POSTURE = Map.of("WALKING", "WALK", "RUNNING", "RUN", "STANDING", "STAND", "SITTING", "SIT", "LYING", "LIE");

    static String clean(String v) { return v == null || v.isBlank() ? null : v.strip(); }

    private static String pick(Map<String, String> t, String v, String field, String msg) {
        v = clean(v);
        if (v == null) return null;
        String r = t.get(v.toUpperCase(Locale.ROOT));
        if (r == null) throw ApiException.invalid(field, msg);
        return r;
    }

    static String direction(String v) { return pick(DIRECTIONS, v, "direction", "方位应为八方之一（如 N、NE 或 北、东北）"); }
    static String externalDirection(String v) { return pick(EXTERNAL_DIRECTIONS, v, "waiyingDirection", "外应方位应为八方之一"); }
    static String posture(String v) { return pick(POSTURES, v, "waiyingState", "动静状态应为行、坐、立等"); }
    static String color(String v) { return pick(COLORS, v, "waiyingColor", "外应颜色应为青、红、黄、白、黑之一"); }

    /** 1–8 或卦代码。 */
    static Integer trigram(String v, String field) {
        v = clean(v);
        if (v == null) return null;
        int i = CODES.indexOf(v);
        if (i >= 0) return i + 1;
        if (v.matches("[1-8]")) return v.charAt(0) - '0';
        throw ApiException.invalid(field, "卦数应为 1–8");
    }

    /** 地支字或 1–12，返回 1–12。 */
    static Integer branch(String v, String field) {
        v = clean(v);
        if (v == null) return null;
        String z = v.length() == 2 && (v.endsWith("时") || v.endsWith("月") || v.endsWith("年")) ? v.substring(0, 1) : v;
        int i = ZHI.indexOf(z);
        if (i >= 0) return i + 1;
        if (v.matches("[1-9]|1[0-2]")) return Integer.parseInt(v);
        throw ApiException.invalid(field, "地支应为子至亥或 1–12");
    }
}
