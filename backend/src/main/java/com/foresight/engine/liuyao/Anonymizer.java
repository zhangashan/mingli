package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.foresight.exception.RuleLoadException;
import com.foresight.output.ModernRewrites;
import com.foresight.output.SourceAnonymizer;
import com.foresight.output.SourceAnonymizer.Rules;

import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.output.SourceAnonymizer.list;

/** 六爻输出层匿名化：复用全站名单 {@link SourceAnonymizer}，另加 liuyao 节的专用规则。 */
final class Anonymizer {
    static final Anonymizer INSTANCE = new Anonymizer(SourceAnonymizer.INSTANCE);

    private final SourceAnonymizer core;
    final String titleMask, personMask;
    final Set<String> keptTitles, keptFiles, keptPersons, idFields;
    final Map<String, String> neutral = new LinkedHashMap<>();
    private final Pattern trigger, idTrigger;
    private final Rules rules, idCleanup;

    private Anonymizer(SourceAnonymizer core) {
        this.core = core;
        titleMask = core.titleMask();
        personMask = core.personMask();
        JsonNode c = core.config().path("liuyao");
        if (!c.isObject()) throw new RuleLoadException("匿名化名单缺少 liuyao 节");
        keptTitles = Set.copyOf(list(c.path("keptTitles")));
        keptFiles = Set.copyOf(list(c.path("keptFiles")));
        keptPersons = Set.copyOf(list(c.path("keptPersons")));
        idFields = Set.copyOf(list(c.path("idFields")));
        c.path("neutralWords").properties().forEach(e -> neutral.put(e.getKey(), e.getValue().asText()));
        trigger = Pattern.compile(c.path("trigger").asText("(?!)"));
        idTrigger = Pattern.compile(c.path("idTrigger").asText("(?!)"));
        rules = Rules.of(c.path("textRules"));
        idCleanup = Rules.of(c.path("idCleanup"));
    }

    String mask(String s) { return core.mask(s); }

    /** 现代文案：匿名化，替换中性用词与流派简称，并去掉正文里的规则编号。 */
    String text(String s) {
        String o = mask(s);
        if (o == null) return null;
        for (var e : neutral.entrySet()) o = o.replace(e.getKey(), e.getValue());
        if (!trigger.matcher(o).find()) return o;
        boolean ids = idTrigger.matcher(o).find();
        o = rules.apply(o);
        return ids ? idCleanup.apply(o) : o;
    }

    List<String> text(List<String> l) { return l == null ? null : l.stream().map(this::text).toList(); }

    /** 引文脱敏：古籍原文不改词（含泛指古代卜法的「古卜」）。现代引文不对外输出。 */
    String quote(String s, boolean classic) { return classic ? mask(s) : text(s); }

    /** 现代来源文案：先换成改写稿，再匿名化。 */
    String modern(String s) { return text(ModernRewrites.LIUYAO.apply(s)); }

    List<String> modern(List<String> l) { return l == null ? null : l.stream().map((String s) -> modern(s)).toList(); }

    /** 出处字段（可带书名号）：未列入保留名单的一律匿名。 */
    String source(String s) {
        if (s == null) return null;
        boolean wrapped = s.length() > 2 && s.startsWith("《") && s.endsWith("》");
        String inner = wrapped ? s.substring(1, s.length() - 1) : s;
        if (keptTitles.contains(inner)) return s;
        return wrapped ? "《" + titleMask + "》" : titleMask;
    }

    String file(String f) {
        if (f == null) return null;
        String n = LiuyaoLoader.normalizeFile(f);
        return keptFiles.contains(n) ? core.source(null, n) : titleMask;
    }

    /** 出处人物：未列入保留名单的现代人物一律匿名。 */
    String person(String s) {
        if (s == null) return null;
        String o = text(s);
        return o.equals(s) && !keptPersons.contains(s) ? personMask : o;
    }

    /** 复制并改写速查数据，原节点不变。 */
    JsonNode tree(JsonNode n) {
        if (n == null) return null;
        if (n.isTextual()) return TextNode.valueOf(modern(n.asText()));
        if (n.isArray()) {
            ArrayNode a = ((ArrayNode) n).arrayNode(n.size());
            n.forEach(x -> a.add(tree(x)));
            return a;
        }
        if (n.isObject()) {
            ObjectNode o = ((ObjectNode) n).objectNode();
            boolean classic = n.hasNonNull("sourceFile") && keptFiles.contains(LiuyaoLoader.normalizeFile(n.get("sourceFile").asText()));
            for (var e : n.properties()) {
                JsonNode v = e.getValue();
                String k = e.getKey();
                JsonNode w;
                if (!classic && (k.equals("sourceQuote") || k.equals("quote"))) { o.putNull(k); continue; }
                if (idFields.contains(k)) w = v.deepCopy();
                else if (!v.isTextual()) w = tree(v);
                else w = switch (k) {
                    case "sourceFile" -> TextNode.valueOf(file(v.asText()));
                    case "source", "book" -> TextNode.valueOf(source(v.asText()));
                    case "sourceQuote", "quote" -> TextNode.valueOf(quote(v.asText(), classic));
                    default -> TextNode.valueOf(classic ? text(v.asText()) : modern(v.asText()));
                };
                o.set(text(k), w);
            }
            return o;
        }
        return n;
    }
}
