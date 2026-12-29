package com.foresight.engine.hepan;

import com.foresight.config.BaziProperties;
import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import com.foresight.dto.BirthInput;
import com.foresight.dto.Chart;
import com.foresight.dto.ChartOptions;
import com.foresight.dto.Hepan;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.engine.feature.FeatureExtractor;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleLoader;
import com.foresight.engine.sanming.SanmingLoader;

import java.util.ArrayList;
import java.util.List;

final class HepanFixture {
    static final BaziTables TABLES = new BaziTables();
    static final List<Rule> BASE = new RuleLoader("classpath:rules/", true, false).load().rules();
    static final List<Rule> LIBRARY = new ArrayList<>(BASE);
    static { LIBRARY.addAll(new SanmingLoader(SanmingLoader.DEFAULT_LOCATION).load().rules()); }
    static final ChartEngine CHARTS = new ChartEngine(TABLES, BaziProperties.defaults(), new FeatureExtractor(TABLES, BaziProperties.defaults(), BASE));
    static final HepanEngine ENGINE = new HepanEngine(TABLES, TiaoHouEngine.standalone().ruleSet(), new HepanRules(LIBRARY));

    static Chart chart(String pillars) { return chart(pillars, Gender.MALE); }

    static Chart chart(String pillars, Gender g) {
        String[] p = pillars.split(" ");
        String hour = p.length > 3 ? p[3] : null;
        return CHARTS.calculate(new BirthInput(CalendarType.PILLARS, g, null, null, null, null, false, null, hour == null,
                new BirthInput.PillarInput(p[0], p[1], p[2], hour), null), ChartOptions.defaults());
    }

    static Hepan.Result compare(String a, String b) { return compare(ENGINE, chart(a), chart(b)); }

    static Hepan.Result compare(HepanEngine e, Chart a, Chart b) {
        return e.compare(e.party("A", null, null, a), e.party("B", null, null, b));
    }

    static List<Hepan.Item> items(Hepan.Result r, String key) {
        return r.sections().stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow().items();
    }
}
