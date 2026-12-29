package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Liuyao.Conclusion;
import com.foresight.engine.liuyao.Board.Line;
import com.foresight.exception.RuleLoadException;
import com.foresight.output.ContentCatalog;

import java.util.*;

import static com.foresight.engine.liuyao.Gz.*;

/** 六爻补录规则。条件为若干项的合取：on 指定爻，is 为须同时满足的标记（! 取反），min/max 限定命中爻数。 */
final class Supplement {
    private record Cond(String on, List<String> is, int min, int max) {}
    private record Item(String topic, String gender, List<Cond> when, Conclusion view) {}

    private static final String[] GUIREN = {"丑未", "子申", "亥酉", "亥酉", "丑未", "子申", "丑未", "午寅", "卯巳", "卯巳"};
    private static final String LU = "寅卯巳午巳午申酉亥子";
    private static final Set<String> YANG_GUA = Set.of("乾", "震", "坎", "艮");
    private static final Set<String> FLAGS = new HashSet<>(List.of("动", "空", "破", "空破", "旺", "衰", "墓", "受克", "受生",
            "生世", "克世", "克应", "阳", "阴", "阳卦", "阴卦", "化墓", "化绝", "马", "天喜", "咸池", "贵人", "亡神", "劫煞", "羊刃", "华盖", "禄"));
    static {
        FLAGS.addAll(LIUQIN); FLAGS.addAll(LIUSHEN);
        for (String q : LIUQIN) FLAGS.add("化" + q);
        for (char c : WX.toCharArray()) FLAGS.add(String.valueOf(c));
    }

    private final List<Item> items = new ArrayList<>();

    Supplement(LiuyaoRuleSet set) {
        Anonymizer a = Anonymizer.INSTANCE;
        for (JsonNode r : ContentCatalog.INSTANCE.file("liuyao")) {
            String id = r.path("id").asText(), topic = r.path("topic").asText(), lv = r.path("level").asText();
            if (!topic.equals("*") && !set.publicTopics.containsKey(topic)) throw new RuleLoadException(id + " 专题未知 " + topic);
            List<Cond> when = new ArrayList<>();
            for (JsonNode w : r.path("when")) {
                Cond c = new Cond(w.path("on").asText(), ContentCatalog.list(w.path("is")), w.path("min").asInt(w.has("max") ? 0 : 1), w.path("max").asInt(6));
                boolean board = c.on().equals("board");
                if (!board && !Set.of("yong", "shi", "ying", "any").contains(c.on()) && !LIUQIN.contains(c.on()))
                    throw new RuleLoadException(id + " 对象未知 " + c.on());
                for (String f : c.is()) {
                    boolean ok = board ? f.matches("六合|游魂|(卦|宫|变宫)=[乾兑离震巽坎艮坤]") : FLAGS.contains(f.startsWith("!") ? f.substring(1) : f);
                    if (!ok) throw new RuleLoadException(id + " 标记未知 " + f);
                }
                when.add(c);
            }
            boolean modern = r.path("modern").asBoolean(false);
            String book = modern ? null : r.path("book").asText().replaceAll("[《》]", "");
            String src = modern ? a.titleMask : a.source(r.path("book").asText());
            String section = topic.equals("*") ? "advanced" : "topicReadings";
            Conclusion v = new Conclusion(id, a.text(r.path("title").asText()), lv, a.text(r.path("text").asText()),
                    a.text(r.path("plainText").asText()), src, modern ? null : a.quote(r.path("quote").asText(), true),
                    "supplement", section, modern ? "OTHER" : "COMMON", modern ? "一家之说" : "通行", lv, List.of(), null, null, null,
                    modern ? a.titleMask : a.source(book), modern ? null : r.path("page").asText(), modern ? null : "PDF", null,
                    !modern, modern ? null : "据扫描本识别，个别字或有讹误", null, null, null, null, null, null, "MAIN");
            items.add(new Item(topic, r.path("gender").asText(null), when, v));
        }
    }

    List<Conclusion> match(Analysis a, String section) {
        List<Conclusion> out = new ArrayList<>();
        outer:
        for (Item i : items) {
            if (!i.view().section().equals(section)) continue;
            if (!i.topic().equals("*") && !i.topic().equals(a.ctx.topic())) continue;
            if (i.gender() != null && !i.gender().equals(a.ctx.gender())) continue;
            TreeSet<Integer> pos = new TreeSet<>();
            for (Cond c : i.when()) {
                if (c.on().equals("board")) {
                    for (String f : c.is()) if (!board(a.b, f)) continue outer;
                    continue;
                }
                List<Line> cand = switch (c.on()) {
                    case "yong" -> List.of(a.y);
                    case "shi" -> List.of(a.s);
                    case "ying" -> List.of(a.r);
                    case "any" -> List.of(a.b.l);
                    default -> a.of(LIUQIN.indexOf(c.on()));
                };
                List<Integer> hit = new ArrayList<>();
                for (Line x : cand) if (c.is().stream().allMatch(f -> f.startsWith("!") != flag(a, x, f.startsWith("!") ? f.substring(1) : f))) hit.add(x.pos);
                if (hit.size() < c.min() || hit.size() > c.max()) continue outer;
                pos.addAll(hit);
            }
            out.add(LiuyaoRuleSet.at(i.view(), List.copyOf(pos)));
        }
        return out;
    }

    private static boolean board(Board b, String f) {
        if (f.equals("六合")) return b.g.liuhe();
        if (f.equals("游魂")) return b.g.youhun();
        String v = f.substring(f.indexOf('=') + 1);
        if (f.startsWith("变宫=")) return b.c != null && b.c.palace().name().equals(v);
        if (f.startsWith("宫=")) return b.g.palace().name().equals(v);
        return b.g.pure() && b.g.palace().name().equals(v);
    }

    private static boolean flag(Analysis a, Line x, String f) {
        Board b = a.b;
        int g = b.d % 4; // 0 申子辰 1 巳酉丑 2 寅午戌 3 亥卯未
        int q = LIUQIN.indexOf(f), s = LIUSHEN.indexOf(f), e = wi(f);
        if (q >= 0) return x.q == q;
        if (s >= 0) return x.spirit == s;
        if (e >= 0) return x.e == e;
        if (f.startsWith("化") && LIUQIN.contains(f.substring(1))) return x.to != null && x.to.qinName().equals(f.substring(1));
        return switch (f) {
            case "动" -> x.moving;
            case "空" -> x.kong;
            case "破" -> x.broken();
            case "空破" -> x.kong || x.broken();
            case "旺" -> a.strong(x);
            case "衰" -> a.weak(x);
            case "墓" -> a.inTomb(x);
            case "受克" -> a.dCtl(x);
            case "受生" -> a.support(x);
            case "生世" -> gen(x.e, a.s.e);
            case "克世" -> ctl(x.e, a.s.e);
            case "克应" -> ctl(x.e, a.r.e);
            case "阳" -> x.yy == 1;
            case "阴" -> x.yy == 0;
            case "阳卦" -> YANG_GUA.contains(b.g.part(x.pos).name());
            case "阴卦" -> !YANG_GUA.contains(b.g.part(x.pos).name());
            case "化墓" -> x.to != null && x.to.b == tomb(x.e) && x.to.b != x.b;
            case "化绝" -> x.to != null && jue(x.e, x.to.b);
            case "马" -> x.b == horse(b.d);
            case "天喜" -> x.b == new int[]{10, 1, 4, 7}[((b.m + 10) % 12) / 3];
            case "咸池" -> x.b == new int[]{9, 6, 3, 0}[g];
            case "亡神" -> x.b == new int[]{11, 8, 5, 2}[g];
            case "劫煞" -> x.b == new int[]{5, 2, 11, 8}[g];
            case "华盖" -> x.b == new int[]{4, 1, 10, 7}[g];
            case "贵人" -> GUIREN[b.dg].contains(zhi(x.b));
            case "禄" -> x.b == ZHI.indexOf(LU.charAt(b.dg));
            case "羊刃" -> b.dg % 2 == 0 && x.b == (ZHI.indexOf(LU.charAt(b.dg)) + 1) % 12;
            default -> false;
        };
    }
}
