package com.foresight.engine.rule;

import com.foresight.config.ForesightProperties;
import org.springframework.stereotype.Component;

@Component
public class RuleRepository {
    private final RuleLoader.RuleSet set;

    public RuleRepository(ForesightProperties props) {
        var r = props.rules();
        this.set = new RuleLoader(r.location(), r.loadDraft(), r.verifySources()).load();
    }

    public RuleLoader.RuleSet get() { return set; }
}
