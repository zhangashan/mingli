package com.foresight.engine.liuyao;

import com.foresight.output.RedlineProbe;
import java.util.*;

public final class LiuyaoRedlineProbe {
    public static Set<String> scan() {
        LiuyaoRuleSet set = LiuyaoEngineTest.SET;
        Set<String> ids = new HashSet<>();
        for (var r : set.rules) {
            ids.add(r.id());
            RedlineProbe.clean("liuyao", r.id(), LiuyaoLoader.shown(r.out()));
        }
        set.xiang.values().forEach(x -> RedlineProbe.clean("liuyao", x.id(), LiuyaoLoader.shown(x.out())));
        RedlineProbe.clean("liuyao", "reference", LiuyaoEngineTest.E.reference());
        RedlineProbe.clean("liuyao", "topics", LiuyaoEngineTest.E.topics());
        for (var r : set.rules) if (r.x() != null) for (String to : r.x().relatedTo())
            if (com.foresight.output.ContentRedline.of("liuyao").registered().containsKey(to)) throw new AssertionError(r.id() + " 引用了已隐藏的 " + to);
        return ids;
    }
    public static String liushen() { return LiuyaoEngineTest.E.reference().liushenOverview().toString(); }
}
