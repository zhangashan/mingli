package com.foresight.engine.feature;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Chart;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** 《三命通会》扩展特征（engine-spec §3），统一写入 sanming.* 命名空间。 */
public final class SanmingFeatures {
    public static final List<String> POSITIONS = List.of(Bazi.POS);
    public static final String NAYIN_TABLE = "/rules/sanming/rules/tables/nayin.json";

    public record Nayin(String name, String element) {}

    private static final List<String> RELATIONS =
            List.of("SAME", "GENERATED_BY_YEAR", "CONTROLLED_BY_YEAR", "CONTROLS_YEAR", "GENERATES_YEAR");
    private static final Map<String, String> FRAMES = new LinkedHashMap<>();
    private static final Map<String, String> PURE = new LinkedHashMap<>();
    static {
        FRAMES.put("申子辰", "WATER"); FRAMES.put("亥卯未", "WOOD"); FRAMES.put("寅午戌", "FIRE"); FRAMES.put("巳酉丑", "METAL");
        PURE.put("寅申巳亥", "四生"); PURE.put("子午卯酉", "四正"); PURE.put("辰戌丑未", "四库");
    }

    private static final class Holder {
        static final Map<String, Nayin> TABLE = load();
    }

    private SanmingFeatures() {}

    private static Map<String, Nayin> load() {
        try (InputStream in = SanmingFeatures.class.getResourceAsStream(NAYIN_TABLE)) {
            if (in == null) throw new RuleLoadException("《三命通会》缺少纳音对照表");
            return parseNayin(new ObjectMapper().readTree(in));
        } catch (IOException e) {
            throw new RuleLoadException("《三命通会》纳音对照表解析失败: " + e.getMessage());
        }
    }

    /** 解析并校验 30 项、覆盖 60 甲子的纳音对照表。 */
    public static Map<String, Nayin> parseNayin(JsonNode table) {
        if (table == null || !table.isArray() || table.size() != 30) throw new RuleLoadException("《三命通会》纳音对照表须为 30 项");
        Map<String, Nayin> out = new HashMap<>();
        for (int i = 0; i < 30; i++) {
            JsonNode row = table.get(i);
            String a = BaziTables.ganZhi(2 * i), b = BaziTables.ganZhi(2 * i + 1);
            Nayin n = new Nayin(row.path("name").asText(""), row.path("element").asText(""));
            JsonNode gz = row.path("ganZhi");
            if (n.name().isBlank() || !BaziTables.ELEMENTS.contains(n.element())
                    || gz.size() != 2 || !a.equals(gz.get(0).asText()) || !b.equals(gz.get(1).asText()))
                throw new RuleLoadException("《三命通会》纳音对照表第 " + (i + 1) + " 项无效");
            out.put(a, n);
            out.put(b, n);
        }
        return Map.copyOf(out);
    }

    public static Map<String, Nayin> nayinTable() { return Holder.TABLE; }

    /** other 相对 year 的纳音生克关系。 */
    public static String relation(String year, String other) {
        return RELATIONS.get(Math.floorMod(Bazi.ei(other) - Bazi.ei(year), 5));
    }

    public static void inject(ChartFeatures f, BaziTables t, Chart c) {
        Chart.Pillars p = c.pillars();
        inject(f, t, new String[]{p.year().ganZhi(), p.month().ganZhi(), p.day().ganZhi(),
                p.hour() == null ? null : p.hour().ganZhi()});
    }

    /** gz 依次为年、月、日、时柱；时柱为 null 时所有依赖时柱的特征置 null。 */
    public static void inject(ChartFeatures f, BaziTables t, String[] gz) {
        Map<String, Nayin> ny = nayinTable();
        boolean full = gz[3] != null;
        String day = gz[2], dm = gan(day), ye = ny.get(gz[0]).element();
        for (int i = 0; i < 4; i++) {
            String pos = Bazi.POS[i], g = gz[i];
            Nayin n = g == null ? null : ny.get(g);
            f.put("sanming.pillar." + pos, g);
            f.put("sanming.pillar." + pos + "Zhi", g == null ? null : zhi(g));
            f.put("sanming.nayin." + pos, n == null ? null : n.name());
            f.put("sanming.nayin." + pos + "Element", n == null ? null : n.element());
            if (i > 0) f.put("sanming.nayin.relation." + pos, n == null ? null : relation(ye, n.element()));
        }
        f.put("sanming.same.monthDayStem", gan(gz[1]).equals(dm));
        f.put("sanming.pillar.hourStemElement", full ? t.element(gan(gz[3])) : null);
        f.put("sanming.dayHour", full ? day + "-" + gz[3] : null);
        f.put("sanming.stemHour", full ? dm + "-" + gz[3] : null);

        List<String> all = full ? List.of(gz) : List.of();
        List<String> others = full ? all.subList(1, 4) : List.of();
        List<String> br = all.stream().map(SanmingFeatures::zhi).toList();
        List<String> chars = new ArrayList<>();
        for (String g : all) { chars.add(gan(g)); chars.add(zhi(g)); }
        List<String> gods = full ? List.of(t.tenGod(dm, gan(gz[0])), t.tenGod(dm, gan(gz[1])), t.tenGod(dm, gan(gz[3]))) : List.of();

        f.put("sanming.otherPillars", full ? List.copyOf(others) : null);
        for (String c : BaziTables.GAN) f.put("sanming.count." + c, full ? Integer.valueOf(Collections.frequency(chars, c)) : null);
        for (String c : BaziTables.ZHI) f.put("sanming.count." + c, full ? Integer.valueOf(Collections.frequency(chars, c)) : null);
        for (String e : BaziTables.ELEMENTS) {
            f.put("sanming.nayin.otherCount." + e, full ? Integer.valueOf((int) others.stream().filter(o -> ny.get(o).element().equals(e)).count()) : null);
            f.put("sanming.branchElement." + e, full ? Integer.valueOf((int) br.stream().filter(b -> t.element(b).equals(e)).count()) : null);
            f.put("sanming.charElement." + e, full ? Integer.valueOf((int) chars.stream().filter(c -> t.element(c).equals(e)).count()) : null);
        }
        for (String x : BaziTables.TEN_GODS) f.put("sanming.stemGod." + x, full ? Integer.valueOf(Collections.frequency(gods, x)) : null);
        for (String g : Bazi.GROUPS) f.put("sanming.stemGroup." + g, full ? Integer.valueOf((int) gods.stream().filter(x -> g.equals(Bazi.group(x))).count()) : null);

        Set<String> set = new HashSet<>(br);
        f.put("sanming.same.dayHourBranch", full ? Boolean.valueOf(br.get(2).equals(br.get(3))) : null);
        f.put("sanming.same.allStems", full ? Boolean.valueOf(all.stream().map(SanmingFeatures::gan).distinct().count() == 1) : null);
        f.put("sanming.same.allBranches", full ? Boolean.valueOf(set.size() == 1) : null);
        f.put("sanming.branchFrame", full ? FRAMES.entrySet().stream().filter(e -> set.containsAll(split(e.getKey())))
                .map(Map.Entry::getValue).findFirst().orElse(null) : null);
        f.put("sanming.pureBranches", full ? PURE.entrySet().stream().filter(e -> set.equals(split(e.getKey())))
                .map(Map.Entry::getValue).findFirst().orElse(null) : null);
        f.put("sanming.foodSameNest", full ? Boolean.valueOf(br.get(3).equals(br.get(0))
                && "食神".equals(t.tenGod(gan(gz[0]), gan(gz[3])))) : null);
    }

    /** 流年与日柱的伏吟、反吟（天干相克且地支相冲）。 */
    public static void injectYear(ChartFeatures f, BaziTables t, String day, String year) {
        f.put("sanming.year.fuYinDay", year.equals(day));
        String a = t.element(gan(year)), b = t.element(gan(day));
        f.put("sanming.year.fanYinDay", (BaziTables.controls(a, b) || BaziTables.controls(b, a))
                && Math.floorMod(BaziTables.zhiIndex(zhi(year)) - BaziTables.zhiIndex(zhi(day)), 12) == 6);
    }

    private static Set<String> split(String s) { return new HashSet<>(Arrays.asList(s.split(""))); }
    private static String gan(String gz) { return gz.substring(0, 1); }
    private static String zhi(String gz) { return gz.substring(1); }
}
