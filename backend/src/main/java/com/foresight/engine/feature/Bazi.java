package com.foresight.engine.feature;

import com.foresight.engine.bazi.BaziTables;
import java.util.*;

/** Small lookup helpers shared by the v2 feature modules. */
final class Bazi {
    static final String[] POS = {"year", "month", "day", "hour"};
    static final List<String> GROUPS = List.of("比劫", "食伤", "财", "官煞", "印");
    static final List<String> LEVELS = List.of("NONE", "WEAK", "MODERATE", "STRONG", "EXCESS");
    static final Map<String, String> ENAME = Map.of("WOOD", "木", "FIRE", "火", "EARTH", "土", "METAL", "金", "WATER", "水");

    private Bazi() {}

    static String group(String god) { return BaziTables.group(god); }
    static int gi(String g) { return GROUPS.indexOf(g); }
    static String generates(String g) { return GROUPS.get((gi(g) + 1) % 5); }
    static String generatedBy(String g) { return GROUPS.get((gi(g) + 4) % 5); }
    static String controls(String g) { return GROUPS.get((gi(g) + 2) % 5); }
    static String controlledBy(String g) { return GROUPS.get((gi(g) + 3) % 5); }

    static int ei(String e) { return BaziTables.ELEMENTS.indexOf(e); }
    static String eShift(String e, int k) { return BaziTables.ELEMENTS.get(Math.floorMod(ei(e) + k, 5)); }
    static String groupElement(String dmElement, String g) { return eShift(dmElement, gi(g)); }
    static String elementGroup(String dmElement, String e) { return GROUPS.get(Math.floorMod(ei(e) - ei(dmElement), 5)); }

    static boolean yang(String gan) { return BaziTables.ganIndex(gan) % 2 == 0; }

    /** Stem of element e with the given polarity. */
    static String stemOf(String e, boolean yang) { return BaziTables.GAN.get(ei(e) * 2 + (yang ? 0 : 1)); }

    static int lv(String level) { return LEVELS.indexOf(level); }
    static boolean atLeast(String level, String min) { return lv(level) >= lv(min); }

    static boolean good(String role) { return "USEFUL".equals(role) || "FAVORABLE".equals(role); }
    static boolean bad(String role) { return "UNFAVORABLE".equals(role); }

    static boolean tomb(String zhi) { return "辰戌丑未".contains(zhi); }
    static boolean cardinal(String zhi) { return "子午卯酉".contains(zhi); }

    static String level(double share, double scale) {
        if (share <= 0) return "NONE";
        if (share < 12 * scale) return "WEAK";
        if (share < 25 * scale) return "MODERATE";
        if (share < 40 * scale) return "STRONG";
        return "EXCESS";
    }

    static double round(double v) { return Math.round(v * 100) / 100.0; }
}
