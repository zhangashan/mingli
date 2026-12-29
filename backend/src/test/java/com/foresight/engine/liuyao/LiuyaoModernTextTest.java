package com.foresight.engine.liuyao;

import com.foresight.ModernOverlap;
import com.foresight.dto.Liuyao.Conclusion;
import com.foresight.engine.liuyao.LiuyaoRuleSet.Rule;
import com.foresight.output.ModernRewrites;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.foresight.engine.liuyao.LiuyaoEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** 六爻全部规则：现代来源不输出引文，文案不照搬原文；古籍原样。 */
class LiuyaoModernTextTest {
    @Test
    void modernQuotesWithheldClassicKept() {
        int modern = 0, classic = 0, rewritten = 0;
        ModernOverlap o = new ModernOverlap("liuyao");
        Anonymizer a = Anonymizer.INSTANCE;
        for (Rule r : SET.rules) {
            Conclusion c = r.view(List.of());
            assertFalse(r.quote().isBlank(), "内部引文应保留 " + r.id());
            o.scan(OM.valueToTree(c));
            if (r.classic()) {
                classic++;
                assertEquals(a.quote(r.quote(), true), c.quote(), r.id());
                assertEquals(a.text(r.text()), c.text(), r.id());
                assertEquals(a.text(r.plain()), c.plainText(), r.id());
                assertEquals(a.text(r.title()), c.title(), r.id());
                continue;
            }
            modern++;
            assertNull(c.quote(), r.id());
            assertNull(c.ocrNotice(), r.id());
            assertTrue(c.source().contains(ModernOverlap.BOOK), r.id());
            assertFalse(c.text() == null || c.text().isBlank(), r.id());
            assertFalse(c.text().equals(r.quote()) && ModernOverlap.han(r.quote()).length() >= ModernOverlap.N, r.id());
            for (String s : new String[]{r.title(), r.text(), r.plain(), r.descriptive(), r.x() == null ? null : r.x().note(), r.x() == null ? null : r.x().chapter()})
                if (ModernRewrites.LIUYAO.find(s) != null || (s != null && LiuyaoRuleSet.REWRITTEN_DESC.containsKey(s))) { rewritten++; break; }
        }
        assertEquals(1135, modern);
        assertEquals(610, classic);
        assertTrue(rewritten > 300, "改写条数 " + rewritten);
        SET.xiang.values().forEach(x -> o.scan(OM.valueToTree(x.view(1))));
        o.scan(OM.valueToTree(E.reference()));
        o.scan(OM.valueToTree(E.topics()));
        ModernRewrites.LIUYAO.values().forEach(o::text);
        assertEquals(List.of(), o.leaks);
        assertEquals(List.of(), o.overlaps());
    }
}
