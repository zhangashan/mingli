package com.foresight.engine.xiaoliuren;

import com.foresight.output.OutputRewriter;
import com.foresight.output.RedlineProbe;
import java.util.*;
import static com.foresight.engine.xiaoliuren.XiaoLiuRenEngineTest.*;

public final class XlrRedlineProbe {
    static void clean(String id, Object o) {
        var out = OutputRewriter.INSTANCE.rewrite(o);
        RedlineProbe.clean("xiaoliuren", id, out);
        if (RedlineProbe.strings(out).contains("withheld")) throw new AssertionError(id + " 输出了已隐藏的条目");
    }

    public static Set<String> scan() {
        var meta = E.meta();
        clean("meta", meta);
        Set<String> ids = new HashSet<>();
        for (var t : meta.topics()) {
            ids.add("/topics/" + t.id());
            if (t.special() != null) continue;
            for (int d = 1; d <= 6; d++) for (String z : List.of("子", "寅", "辰", "午", "申", "戌")) clean(t.id(), time(d, z, t.id(), d % 2 == 0 ? "MALE" : "FEMALE"));
        }
        for (int d = 1; d <= 12; d++) for (String g : List.of("MALE", "FEMALE")) {
            clean("FATE", run(req("mode", "FATE", "gender", g, "birth", lunar(d, d, XlrRules.BRANCHES.get(d - 1)))));
            clean("QUICK", run(req("mode", "QUICK", "gender", g, "birth", lunar(9, 3, "子"), "moment", lunar(1, d, "午"))));
        }
        for (int d = 1; d <= 6; d++) clean("AUSPICIOUS", run(req("mode", "TIME", "topic", "AUSPICIOUS", "moment", lunar(1, d, "子"))));
        clean("NAME", run(req("mode", "TIME", "topic", "NAME", "name", "李小龙")));
        clean("CODE", run(req("mode", "TIME", "topic", "CODE", "code", "15114117548")));
        return ids;
    }
}
