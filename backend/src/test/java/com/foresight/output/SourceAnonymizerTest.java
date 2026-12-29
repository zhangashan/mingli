package com.foresight.output;

import com.foresight.dto.Citation;
import com.foresight.dto.XiaoLiuRen;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SourceAnonymizerTest {
    final SourceAnonymizer a = SourceAnonymizer.INSTANCE;

    @Test
    void singleConfig() {
        assertFalse(Files.exists(Path.of("src/main/resources/rules/liuyao/anonymize.json")));
        assertTrue(a.config().has("liuyao"));
    }

    @Test
    void titlesAndPersons() {
        String w = "某知名大师", n = "（某知名大师评注）";
        assertEquals("《子平真诠》" + n + "转述《滴天髓》" + n, a.text("《子平真诠评注》转述《滴天髓征义》"));
        assertEquals("据《穷通宝鉴》" + n, a.text("据穷通宝鉴评注"));
        assertEquals(a.text("《子平真诠评注》"), a.text(a.text("《子平真诠评注》")));
        assertEquals(w + "曰", a.text("徐乐吾曰"));
        assertEquals(w + "曰", a.text("韦千里曰"));
        String old = "沈孝瞻、刘基、任铁樵、任氏曰、徐大升、万民英、邵雍；《梅花易数》《滴天髓阐微》";
        assertEquals(old, a.text(old));
        assertEquals("讲义气，占卜", a.text("讲义气，占卜"));
        assertEquals("不知名著作与《不知名著作》", a.text("64卦卦名信息含义.txt与《八卦深入了解》"));
        assertEquals("1、乾为天", a.text("卦名信息含义·1、乾为天"));
        assertEquals("原典卷一·为人占，第218至219行。", a.text("第1节课第25页「为人占」；原典卷一·为人占，第218至219行，二者同文。"));
        assertEquals("他本有此标题", a.text("《四库未收子部珍本汇刊〔五〕·穷通宝鉴评注》第 124 页有此标题"));
        assertEquals("参考资料列举", a.text("讲义列举"));
    }

    @Test
    void citations() {
        OutputRewriter r = OutputRewriter.INSTANCE;
        Citation raw = new Citation("子平真诠评注", "论用神", 1, 2, "原文", null);
        assertEquals(new Citation("子平真诠（某知名大师评注）", "论用神", 1, 2, "原文", null), r.citation(raw));
        assertEquals("子平真诠评注", raw.book());
        assertEquals("穷通宝鉴（某知名大师评注）", a.book("穷通宝鉴评注"));
        assertEquals("滴天髓（某知名大师评注）", a.book("滴天髓征义"));
        for (String f : List.of("sanming_wan_utf8.txt", "sanming_pdf_clean.txt"))
            assertEquals("《三命通会》（万民英）", r.citation(new Citation("《三命通会》", "甲", 1, 1, "文", null, f, "卷八")).source());
        Citation m = r.citation(new Citation("《先天八卦与后天八卦》", "区别", 1, 1, "文", null, "先天八卦与后天八卦.txt", null));
        assertEquals("《不知名著作》", m.book());
        assertEquals("不知名著作", m.source());
        Citation z = r.citation(new Citation("《周易·卦辞》", "甲", 1, 1, "文", null, "卦辞.txt", null));
        assertEquals("《周易·卦辞》", z.book());
        assertEquals("《周易》", z.source());
        assertEquals("《梅花易数》（邵雍）", a.source("《梅花易数》", "梅花易数-宋-邵雍.txt"));
        var x = r.cite(new XiaoLiuRen.Cite("小六壬马前课", "第一章", "《小六壬马前课·第一章》", 1, 1, "文", null));
        assertEquals("不知名著作", x.book());
        assertEquals("《不知名著作·第一章》", x.source());
    }
}
