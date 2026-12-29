package com.foresight.engine.meihua;

import com.foresight.output.OutputRewriter;
import com.foresight.output.RedlineProbe;
import java.util.*;

public final class MeihuaRedlineProbe {
    static void clean(String mod, String id, Object o) { RedlineProbe.clean(mod, id, OutputRewriter.INSTANCE.rewrite(o)); }

    public static Set<String> meihua() {
        MeihuaRuleSet s = MeihuaEngineTest.SET;
        Set<String> ids = new HashSet<>();
        for (var l : List.of(s.tiYong, s.topics, s.practice)) for (var r : l) { ids.add(r.id()); clean("meihua", r.id(), r.view()); }
        clean("meihua", "trigrams", MeihuaEngineTest.E.trigrams());
        clean("meihua", "topics", MeihuaEngineTest.E.topics());
        clean("meihua", "hexagrams", List.copyOf(s.hexagrams.values()));
        clean("meihua", "relations", List.copyOf(s.relations.values()));
        return ids;
    }

    public static Set<String> cezi() {
        CeziRuleSet s = CeziEngineTest.SET;
        Set<String> ids = new HashSet<>();
        for (var l : List.of(s.core, s.dict, s.practice)) for (var r : l) { ids.add(r.id()); clean("cezi", r.id(), r.view(null, null)); }
        clean("cezi", "meta", CeziEngineTest.E.meta());
        return ids;
    }
}
