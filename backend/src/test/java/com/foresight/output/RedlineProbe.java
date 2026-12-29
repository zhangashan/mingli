package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 红线扫描的公共断言。 */
public final class RedlineProbe {
    private static final ObjectMapper OM = new ObjectMapper().findAndRegisterModules();

    public static void strings(JsonNode n, List<String> out) {
        if (n.isTextual()) out.add(n.asText());
        else n.forEach(x -> strings(x, out));
    }

    public static List<String> strings(Object o) {
        List<String> out = new ArrayList<>();
        strings(o instanceof JsonNode j ? j : OM.valueToTree(o), out);
        return out;
    }

    public static void clean(String module, String id, Collection<String> texts) {
        ContentRedline r = ContentRedline.of(module);
        for (String s : texts) {
            String h = r.find(s);
            if (h != null) fail(module + " " + id + " 命中 " + h + "：" + s);
        }
    }

    public static void clean(String module, String id, Object o) { clean(module, id, strings(o)); }

    /** 登记的条目都确实存在且未输出；自动命中的规则必须登记，便于逐条复核。 */
    public static void settled(String module, Collection<String> published) {
        ContentRedline r = ContentRedline.of(module);
        Map<String, String> hidden = new TreeMap<>(r.hidden());
        hidden.keySet().removeIf(k -> k.contains("#"));
        assertEquals(new TreeSet<>(r.registered().keySet()), new TreeSet<>(hidden.keySet()), module + " 隐藏条目与登记不一致 " + hidden);
        for (String id : hidden.keySet()) assertFalse(published.contains(id), id + " 仍在输出");
        assertFalse(published.isEmpty(), module);
    }
}
