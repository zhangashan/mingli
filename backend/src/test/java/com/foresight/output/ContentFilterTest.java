package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

import static org.junit.jupiter.api.Assertions.*;

class ContentFilterTest {
    static final ObjectMapper OM = new ObjectMapper();
    static final String NONE = "本专项暂无匹配的文档规则";

    @ParameterizedTest
    @CsvSource({
            "婚姻共命中3条文档规则：甲、乙、丙。, 甲, 婚姻共命中2条文档规则：乙、丙。",
            "婚姻共命中3条文档规则：甲、乙、丙。, 乙, 婚姻共命中2条文档规则：甲、丙。",
            "婚姻共命中3条文档规则：甲、乙、丙。, 丙, 婚姻共命中2条文档规则：甲、乙。",
            "婚姻共命中3条文档规则：甲、乙、丙。, 甲|丙, 婚姻共命中1条文档规则：乙。",
            "婚姻共命中2条文档规则：甲、乙、丙。, 乙、丙, 婚姻共命中1条文档规则：甲。",
            "婚姻共命中1条文档规则：甲。, 甲, " + NONE,
            "婚姻共命中2条文档规则：甲、乙。, 甲|乙, " + NONE,
            "婚姻共命中2条文档规则：甲、乙, 乙, 婚姻共命中1条文档规则：甲"})
    void summaryDropsHiddenTitles(String in, String gone, String expected) {
        assertEquals(expected, ContentFilter.summary(in, List.of(gone.split("\\|"))));
    }

    @Test
    void crossCategoryEntriesAreTagged() {
        ContentCatalog c = ContentCatalog.INSTANCE;
        assertTrue(c.entry("SUP-LY-061").categories().contains("DEATH_DATE"));
        assertTrue(c.entry("SUP-QT-031").categories().contains("DEATH_DATE"));
        for (String id : List.of("SUP-SM-035", "SUP-HP-005", "SUP-BZ-027")) assertTrue(c.entry(id).categories().contains("FEMALE_NEGATIVE"), id);
        assertTrue(c.entry("SUP-LY-043").categories().contains("KIN_HARM"));
    }

    /** 补录条目的对外文字命中某类别关键词时，必须标注该类别。 */
    @Test
    void keywordsMatchTags() throws Exception {
        JsonNode rules = OM.readTree(Path.of("src/test/resources/content-keywords.json").toFile()).get("rules");
        List<String> files = new ArrayList<>(ContentCatalog.FILES);
        files.add("cezi");
        try (var s = Files.list(Path.of("src/main/resources", ContentCatalog.DIR))) {
            for (Path p : s.toList()) {
                String f = p.getFileName().toString().replace(".json", "");
                assertTrue(f.equals("categories") || files.contains(f), f + " 未纳入类别复核");
            }
        }
        List<String> missing = new ArrayList<>();
        for (String f : files) {
            JsonNode all = ContentCatalog.INSTANCE.file(f);
            for (JsonNode r : f.equals("cezi") ? all.get("extra") : all) {
                StringBuilder b = new StringBuilder();
                for (String k : List.of("title", "text", "plainText")) b.append(r.path(k).asText("")).append('｜');
                if (!r.path("modern").asBoolean(false)) {
                    b.append(r.path("quote").asText("")).append('｜');
                    for (JsonNode c : r.path("citations")) b.append(c.path("quote").asText("")).append('｜');
                }
                List<String> tags = ContentCatalog.list(r.get("contentCategories"));
                for (var e : rules.properties()) {
                    assertNotNull(ContentCatalog.INSTANCE.category(e.getKey()), e.getKey());
                    if (tags.contains(e.getKey())) continue;
                    String t = b.toString();
                    for (String ig : List.of(e.getValue().path("ignoreIn").path(f).asText(""), e.getValue().path("ignore").asText("")))
                        if (!ig.isEmpty()) t = t.replaceAll(ig, "");
                    Matcher m = Pattern.compile(e.getValue().get("match").asText()).matcher(t);
                    if (m.find()) missing.add(r.path("id").asText() + " 含「" + m.group() + "」但未标注 " + e.getKey());
                }
            }
        }
        assertEquals(List.of(), missing);
    }
}
