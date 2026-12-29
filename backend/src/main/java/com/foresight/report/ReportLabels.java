package com.foresight.report;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 枚举值的展示文字，与前端 utils/bazi.ts、utils/bookTitle.ts、TiaoHouBoard.vue 保持一致。 */
final class ReportLabels {
    private ReportLabels() {}

    static final Map<String, String> LEVEL = Map.of("GOOD", "顺遂", "FAIR", "平稳", "MIXED", "参半", "CAUTION", "谨慎");
    static final Map<String, String> POLARITY = Map.of("POSITIVE", "吉", "NEUTRAL", "平", "NEGATIVE", "阻", "CAUTION", "慎");
    static final Map<String, String> STRENGTH = Map.of("VERY_STRONG", "极旺", "STRONG", "偏旺", "BALANCED", "中和", "WEAK", "偏弱", "VERY_WEAK", "极弱");
    static final Map<String, String> RELATION = Map.of("HE", "天干五合", "LIUHE", "六合", "SANHE", "三合", "SANHUI", "三会", "CHONG", "冲", "XING", "刑", "HAI", "害");
    static final Map<String, String> POSITION = Map.of("year", "年柱", "month", "月柱", "day", "日柱", "hour", "时柱");
    static final Map<String, String> ROLE = Map.of("PRIMARY", "首选调候", "SECONDARY", "辅助用神", "TABOO", "忌神天干");
    static final Map<String, String> STATUS = Map.of("REVEALED", "透干", "HIDDEN", "藏支", "ABSENT", "缺失");
    static final Map<String, String> GRADE = Map.of("吉", "调候得宜", "平", "调候尚可", "慎", "调候有偏", "凶", "调候欠佳");
    static final Map<String, String> HALF = Map.of("EARLY", "月令前半", "LATE", "月令后半");

    static String of(Map<String, String> m, String k) { return k == null ? "" : m.getOrDefault(k, k); }

    static String school(String s) {
        if ("ZHENQUAN_GUANSHA".equals(s)) return "《子平真诠》官煞派";
        if ("DITIAN_SHISHANG".equals(s)) return "《滴天髓》食伤派";
        return "";
    }

    static String pattern(String p) {
        if (p == null || p.isBlank()) return null;
        return p.endsWith("格") ? p : p + "格";
    }

    static String grade(String g) { return g == null ? "" : GRADE.containsKey(g) ? g + " · " + GRADE.get(g) : g; }

    static String effect(String type, String stem, String scope) {
        String who = "此" + scope + (stem == null ? "" : stem);
        return switch (type == null ? "" : type) {
            case "SUPPLEMENT" -> who + "可补足原局所缺的调候用神";
            case "BREAK" -> who + "可能牵制原局调候，有破局之虞";
            case "ASSIST" -> who + "可为调候辅助";
            case "DISTURB" -> who + "对调候略有干扰";
            default -> who + (type == null ? "" : type);
        };
    }

    static String position(String p) {
        for (var e : POSITION.entrySet()) {
            if (p.startsWith(e.getKey()))
                return e.getValue().charAt(0) + (p.endsWith("Gan") ? "干" : p.endsWith("Zhi") ? "支" : "柱");
        }
        return p;
    }

    static String range(Integer a, Integer b, String suffix) {
        if (a != null && b != null) return a + "–" + b + suffix;
        if (a != null) return a + suffix + "起";
        if (b != null) return "至" + b + suffix;
        return "";
    }

    static String element(String g) {
        if (g == null || g.isEmpty()) return "";
        char c = g.charAt(0);
        if ("甲乙寅卯木".indexOf(c) >= 0) return "wood";
        if ("丙丁巳午火".indexOf(c) >= 0) return "fire";
        if ("戊己辰戌丑未土".indexOf(c) >= 0) return "earth";
        if ("庚辛申酉金".indexOf(c) >= 0) return "metal";
        if ("壬癸亥子水".indexOf(c) >= 0) return "water";
        return "";
    }

    static final Map<String, String> ELEMENT = Map.of("wood", "木", "fire", "火", "earth", "土", "metal", "金", "water", "水");

    private static final Pattern NOTE = Pattern.compile("[（(]([^（）()]*)[）)]");

    /** 「子平真诠（某知名大师评注）」→「《子平真诠》（某知名大师评注）」。 */
    static String book(String raw) {
        if (raw == null || raw.isBlank()) return "";
        List<String> notes = new ArrayList<>();
        Matcher m = NOTE.matcher(raw.trim());
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = m.group(1).replaceAll("[《》〈〉]", "").trim();
            if (!v.isEmpty() && !notes.contains(v)) notes.add(v);
            m.appendReplacement(sb, "");
        }
        m.appendTail(sb);
        String name = sb.toString().replaceAll("[《》〈〉（）()]", "").trim();
        if (name.isEmpty()) return "";
        return "《" + name + "》" + (notes.isEmpty() ? "" : "（" + String.join("、", notes) + "）");
    }
}
