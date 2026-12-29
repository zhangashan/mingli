package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Citation;
import com.foresight.dto.XiaoLiuRen;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.output.ModernRewrites;
import com.foresight.output.OutputRewriter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static com.foresight.SitewideAnonymizeTest.birth;
import static com.foresight.SitewideAnonymizeTest.m;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** 现代著作：接口不输出原文引文，正文改写；古籍与评注本引文照旧。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModernTextOutputTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired XlrRules xlr;

    JsonNode call(String path, Object body) throws Exception {
        var b = request(body == null ? HttpMethod.GET : HttpMethod.POST, "/api/v1" + path);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        var r = mvc.perform(b).andReturn().getResponse();
        String txt = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(200, r.getStatus(), path + " -> " + txt);
        return om.readTree(txt).get("data");
    }

    static void clean(ModernOverlap o) {
        assertEquals(List.of(), o.leaks);
        assertEquals(List.of(), o.overlaps());
        assertTrue(o.modern > 0);
    }

    @Test
    void citationAndStoredTree() throws Exception {
        OutputRewriter w = OutputRewriter.INSTANCE;
        for (String b : List.of("《八卦深入了解》", "小六壬马前课", "命理寻源")) {
            assertNull(w.citation(new Citation(b, "章", 1, 2, "原文", null)).quote());
            assertTrue(w.tree(om.valueToTree(m("book", b, "quote", "原文"))).get("quote").isNull());
        }
        assertNull(w.citation(new Citation("某书", "章", 1, 2, "原文", null, "先天八卦与后天八卦.txt", null)).quote());
        for (String b : List.of("《梅花易数》", "原注滴天髓", "《三命通会》", "子平真诠评注", "穷通宝鉴评注", "渊海子平")) {
            assertEquals("原文", w.citation(new Citation(b, "章", 1, 2, "原文", null)).quote(), b);
            assertEquals("原文", w.tree(om.valueToTree(m("book", b, "quote", "原文"))).get("quote").asText(), b);
        }
        var fallback = w.typed(new XiaoLiuRen.Conclusion("题", "未登记的原文", "白话", "NEUTRAL", List.of(), List.of()));
        assertEquals("白话", fallback.text());
    }

    @Test
    void baziKeepsClassicQuotes() throws Exception {
        ModernOverlap o = new ModernOverlap("meihua");
        JsonNode b = call("/readings/batch", m("birth", birth(1), "topics", List.of("OVERALL", "CHILDREN", "TIAO_HOU"), "save", false, "includeSanming", true));
        for (JsonNode c : b.findParents("quote")) {
            if ("现代批注".equals(c.path("chapter").asText())) {
                assertTrue(c.path("book").asText().contains(ModernOverlap.BOOK));
                assertTrue(c.path("quote").asText("").isBlank());
                continue;
            }
            assertFalse(c.path("book").asText().contains(ModernOverlap.BOOK));
            assertFalse(c.path("quote").asText("").isBlank());
            o.classicBooks.add(c.path("book").asText());
        }
        assertTrue(o.classicBooks.contains("穷通宝鉴（某知名大师评注）"), o.classicBooks.toString());
        assertTrue(o.classicBooks.contains("《三命通会》"), o.classicBooks.toString());
        assertTrue(call("/readings/sanming", m("birth", birth(2))).findValuesAsText("quote").size() > 0);
    }

    @Test
    void meihua() throws Exception {
        ModernOverlap o = new ModernOverlap("meihua");
        o.scan(call("/meta/meihua/trigrams", null));
        o.scan(call("/meta/meihua/version", null));
        int i = 0;
        for (JsonNode t : call("/meta/meihua/topics", null)) {
            JsonNode d = call("/meihua/divine", m("method", "MANUAL", "topic", t.get("code").asText(), "datetime", "2024-03-15T16:00",
                    "upperTrigram", 1 + i % 8, "lowerTrigram", 1 + (i * 3 + 2) % 8, "movingLine", 1 + i % 6));
            for (JsonNode c : d.findParents("quote")) o.scan(c);
            i++;
        }
        ModernRewrites.MEIHUA.values().forEach(o::text);
        clean(o);
        assertTrue(o.classicBooks.contains("《梅花易数》"), o.classicBooks.toString());
    }

    @Test
    void xiaoLiuRen() throws Exception {
        ModernOverlap o = new ModernOverlap("xiaoliuren");
        JsonNode meta = o.scan(call("/xiaoliuren/meta", null));
        int i = 0;
        for (JsonNode t : meta.get("topics")) {
            o.scan(call("/xiaoliuren/divine", m("mode", "TIME", "topic", t.get("id").asText(), "gender", i % 2 == 0 ? "FEMALE" : "MALE",
                    "moment", m("calendarType", "SOLAR", "solarDate", String.format("2025-%02d-%02d", 1 + i % 12, 3 + i % 25), "time", String.format("%02d:00", i % 24)),
                    "birth", m("calendarType", "SOLAR", "solarDate", "1990-12-20", "time", "08:00"),
                    "age", 20, "pregnancyMonth", 5, "name", "张三", "code", "15114117548")));
            i++;
        }
        for (JsonNode q : meta.get("quickItems"))
            o.scan(call("/xiaoliuren/divine", m("mode", "QUICK", "topic", q.asText(), "gender", "MALE",
                    "moment", m("calendarType", "SOLAR", "solarDate", "2025-03-08", "time", "10:00"),
                    "birth", m("calendarType", "SOLAR", "solarDate", "1990-12-20", "time", "08:00"))));
        // 全部条目
        List<JsonNode> all = xlr.root().findParents("citation");
        assertEquals(507, all.size());
        for (JsonNode e : all) {
            XiaoLiuRen.Conclusion raw = XlrRules.conclusion("题", e);
            XiaoLiuRen.Conclusion out = OutputRewriter.INSTANCE.typed(raw);
            assertFalse(raw.citations().get(0).quote().isBlank());
            assertNull(out.citations().get(0).quote());
            assertFalse(out.text() == null || out.text().isBlank());
            o.scan(om.valueToTree(out));
        }
        ModernRewrites.XIAOLIUREN.values().forEach(o::text);
        clean(o);
        assertEquals(0, o.classic);
    }

    @Test
    void liuyao() throws Exception {
        ModernOverlap o = new ModernOverlap("liuyao");
        o.scan(call("/meta/liuyao/reference", null));
        int i = 0;
        for (String s : List.of("STANDARD", "ZHU_CHENBIN")) for (JsonNode t : call("/meta/liuyao/topics", null)) {
            o.scan(call("/liuyao/divine", m("method", "MANUAL", "school", s, "topic", t.get("code").asText(), "datetime", "2025-06-10T10:00",
                    "hexagramKey", String.format("H%02d", 2 + i * 2), "movingLines", List.of(1 + i % 6, 1 + (i + 2) % 6))));
            i++;
        }
        clean(o);
        assertTrue(o.classic > 0);
    }
}
