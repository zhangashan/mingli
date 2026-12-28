package com.foresight.engine.bazi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.*;

/** Lookup tables loaded from rules/tables. */
@Component
public class BaziTables {
    public static final List<String> GAN = List.of("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸");
    public static final List<String> ZHI = List.of("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥");
    public static final List<String> ELEMENTS = List.of("WOOD", "FIRE", "EARTH", "METAL", "WATER");
    public static final List<String> TEN_GODS = List.of("比肩", "劫财", "食神", "伤官", "偏财", "正财", "七煞", "正官", "偏印", "正印");
    public static final Map<String, List<String>> GROUPS = new LinkedHashMap<>();
    static {
        GROUPS.put("比劫", List.of("比肩", "劫财"));
        GROUPS.put("食伤", List.of("食神", "伤官"));
        GROUPS.put("财", List.of("偏财", "正财"));
        GROUPS.put("官煞", List.of("七煞", "正官"));
        GROUPS.put("印", List.of("偏印", "正印"));
    }

    public record Hidden(String gan, String weight) {}
    public record Segment(String stem, int days) {}
    public record Command(String solarTerm, List<Segment> segments) {}

    private final Map<String, Map<String, String>> tenGods = new HashMap<>();
    private final Map<String, String> element = new HashMap<>();
    private final Map<String, List<Hidden>> hidden = new HashMap<>();
    private final Map<String, Command> commands = new HashMap<>();
    private final Map<String, List<List<String>>> relations = new LinkedHashMap<>();
    private final Map<String, Map<String, String>> stages = new HashMap<>();

    public BaziTables() {
        ObjectMapper om = new ObjectMapper();
        JsonNode t = load(om, "ten-gods.json");
        t.get("elements").fields().forEachRemaining(e -> element.put(e.getKey(), e.getValue().asText()));
        t.get("branchElements").fields().forEachRemaining(e -> element.put(e.getKey(), e.getValue().asText()));
        t.get("table").fields().forEachRemaining(e -> tenGods.put(e.getKey(), strMap(e.getValue())));
        load(om, "hidden-stems.json").fields().forEachRemaining(e -> {
            List<Hidden> l = new ArrayList<>();
            e.getValue().forEach(n -> l.add(new Hidden(n.get("gan").asText(), n.get("weight").asText())));
            hidden.put(e.getKey(), List.copyOf(l));
        });
        load(om, "month-command.json").get("months").fields().forEachRemaining(e -> {
            List<Segment> s = new ArrayList<>();
            e.getValue().get("segments").forEach(n -> s.add(new Segment(n.get("stem").asText(), n.get("days").asInt())));
            commands.put(e.getKey(), new Command(e.getValue().get("solarTerm").asText(), List.copyOf(s)));
        });
        load(om, "relations.json").fields().forEachRemaining(e -> {
            List<List<String>> l = new ArrayList<>();
            e.getValue().forEach(n -> { List<String> m = new ArrayList<>(); n.forEach(x -> m.add(x.asText())); l.add(List.copyOf(m)); });
            relations.put(e.getKey(), l);
        });
        load(om, "twelve-stages.json").get("table").fields().forEachRemaining(e -> stages.put(e.getKey(), strMap(e.getValue())));
    }

    private static Map<String, String> strMap(JsonNode n) {
        Map<String, String> m = new HashMap<>();
        n.fields().forEachRemaining(e -> m.put(e.getKey(), e.getValue().asText()));
        return m;
    }

    private static JsonNode load(ObjectMapper om, String name) {
        try (InputStream in = BaziTables.class.getResourceAsStream("/rules/tables/" + name)) {
            if (in == null) throw new RuleLoadException("缺少查表数据 " + name);
            return om.readTree(in);
        } catch (java.io.IOException e) {
            throw new RuleLoadException("查表数据解析失败 " + name + ": " + e.getMessage());
        }
    }

    public String tenGod(String dayMaster, String gan) { return tenGods.get(dayMaster).get(gan); }
    public String element(String ganOrZhi) { return element.get(ganOrZhi); }
    public List<Hidden> hidden(String zhi) { return hidden.get(zhi); }
    public String mainStem(String zhi) { return hidden.get(zhi).get(0).gan(); }
    public Command command(String zhi) { return commands.get(zhi); }
    public List<List<String>> relations(String type) { return relations.getOrDefault(type, List.of()); }
    public String stage(String gan, String zhi) { return stages.get(gan).get(zhi); }

    public boolean paired(String type, String a, String b) {
        for (List<String> p : relations(type)) {
            if ((p.get(0).equals(a) && p.get(1).equals(b)) || (p.get(0).equals(b) && p.get(1).equals(a))) return true;
        }
        return false;
    }

    public static String group(String tenGod) {
        for (var e : GROUPS.entrySet()) if (e.getValue().contains(tenGod)) return e.getKey();
        return null;
    }

    public static int ganIndex(String g) { return GAN.indexOf(g); }
    public static int zhiIndex(String z) { return ZHI.indexOf(z); }

    public static String ganZhi(int index) {
        int i = Math.floorMod(index, 60);
        return GAN.get(i % 10) + ZHI.get(i % 12);
    }

    public static int indexOf(String gz) {
        if (gz == null || gz.length() != 2) return -1;
        int g = ganIndex(gz.substring(0, 1)), z = zhiIndex(gz.substring(1));
        if (g < 0 || z < 0 || g % 2 != z % 2) return -1;
        for (int i = g; i < 60; i += 10) if (i % 12 == z) return i;
        return -1;
    }

    public static int yearIndex(int year) { return Math.floorMod(year - 4, 60); }

    public static boolean generates(String a, String b) { return (ELEMENTS.indexOf(a) + 1) % 5 == ELEMENTS.indexOf(b); }
    public static boolean controls(String a, String b) { return (ELEMENTS.indexOf(a) + 2) % 5 == ELEMENTS.indexOf(b); }
}
