package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.engine.liuyao.LiuyaoRedlineProbe;
import com.foresight.engine.meihua.MeihuaRedlineProbe;
import com.foresight.engine.qiongtong.QtLoader;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleLoader;
import com.foresight.engine.sanming.SanmingLoader;
import com.foresight.engine.xiaoliuren.XlrRedlineProbe;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** 全站规则库内容红线扫描。 */
class ContentRedlineTest {
    static final Path RULES = Path.of("src/main/resources/rules");

    static Set<String> scan(String mod, List<Rule> rules, Set<String> books) {
        Set<String> ids = new HashSet<>();
        for (Rule r : rules) {
            ids.add(r.id());
            var t = r.then();
            List<String> s = ContentRedline.texts(r.citations(), t.title(), t.textTemplate(), t.plainTextTemplate());
            if (t.tags() != null) s.addAll(t.tags());
            RedlineProbe.clean(mod, r.id(), s);
            r.citations().forEach(c -> books.add(c.book()));
        }
        return ids;
    }

    @Test
    void everyRuleSetIsCovered() throws Exception {
        assertEquals(Set.of("bazi", "sanming", "qiongtong", "meihua", "cezi", "liuyao", "xiaoliuren"), ContentRedline.modules());
        Set<String> known = Set.of("tables", "templates", "sources", "sanming", "qiongtong", "meihua", "liuyao", "xiaoliuren", "hepan");
        try (Stream<Path> s = Files.list(RULES)) {
            s.filter(Files::isDirectory).forEach(d -> assertTrue(known.contains(d.getFileName().toString()), "新增规则库未纳入红线扫描：" + d));
        }
        assertTrue(Files.exists(RULES.resolve("hepan/redline.json")));
    }

    @Test
    void baziBooks() {
        var set = new RuleLoader("classpath:rules/", true, true).load();
        Set<String> books = new HashSet<>();
        RedlineProbe.settled("bazi", scan("bazi", set.rules(), books));
        assertTrue(books.containsAll(RuleLoader.PHASE2_BOOKS), books.toString());
        RedlineProbe.clean("bazi", "templates", set.templates());
    }

    @Test
    void sanming() { RedlineProbe.settled("sanming", scan("sanming", new SanmingLoader(SanmingLoader.DEFAULT_LOCATION).load().rules(), new HashSet<>())); }

    @Test
    void qiongtong() {
        var set = new QtLoader(QtLoader.DEFAULT_LOCATION).load();
        Set<String> ids = new HashSet<>();
        for (var r : set.rules()) {
            ids.add(r.id());
            RedlineProbe.clean("qiongtong", r.id(), ContentRedline.texts(r.citations(), r.textTemplate(), r.plainTextTemplate()));
        }
        for (var c : set.cells()) RedlineProbe.clean("qiongtong", c.dayStem() + c.monthBranch(),
                ContentRedline.texts(c.citations(), c.climate(), c.corePrinciple().classical(), c.corePrinciple().plain()));
        RedlineProbe.settled("qiongtong", ids);
    }

    @Test void meihua() { RedlineProbe.settled("meihua", MeihuaRedlineProbe.meihua()); }
    @Test void cezi() { RedlineProbe.settled("cezi", MeihuaRedlineProbe.cezi()); }
    @Test void xiaoliuren() { RedlineProbe.settled("xiaoliuren", XlrRedlineProbe.scan()); }

    @Test
    void liuyaoAllBatches() {
        Set<String> ids = LiuyaoRedlineProbe.scan();
        RedlineProbe.settled("liuyao", ids);
        for (String p : List.of("LY-ADV-", "LY-B2", "LY-B3")) assertTrue(ids.stream().anyMatch(i -> i.startsWith(p)), p);
    }

    @Test
    void hepan() throws Exception {
        JsonNode n = new ObjectMapper().readTree(RULES.resolve("hepan/hepan-rules.json").toFile());
        RedlineProbe.clean("bazi", "hepan", n);
    }

    @Test
    void boundaries() {
        ContentRedline bazi = ContentRedline.of("bazi"), ly = ContentRedline.of("liuyao"), xlr = ContentRedline.of("xiaoliuren");
        for (String s : List.of("命带驿马", "日坐空亡", "咸池", "桃花煞", "小儿关煞", "天乙贵人", "文昌", "华盖", "孤辰寡宿", "劫煞", "亡神",
                "天罗地网", "白虎煞", "丧门", "吊客", "死期", "克夫", "若思按", "股票", "彩票", "赌博", "怀胎男女", "生男生女"))
            assertNotNull(bazi.find(s), s);
        for (String s : List.of("白虎持势", "羊刃驾杀", "坟墓", "生产顺利")) assertNull(bazi.find(s), s);
        for (String s : List.of("青龙", "朱雀", "勾陈", "螣蛇", "白虎临官鬼", "玄武", "用神空亡")) assertNull(ly.find(s), s);
        assertNull(xlr.find("落空亡宫"));
        for (String s : List.of("青龙", "朱雀", "勾陈", "白虎", "玄武")) assertTrue(LiuyaoRedlineProbe.liushen().contains(s), s);
    }
}
