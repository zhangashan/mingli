package com.foresight.engine.meihua;

import com.foresight.engine.meihua.MeihuaRuleSet.*;
import com.foresight.exception.ApiException;

import java.util.*;

/** 按 casting_methods.json 的公式起卦，并推本卦、互卦、变卦与体用。爻串自下而上。 */
final class MeihuaCaster {
    record Cast(CastMethod method, long upperSum, long lowerSum, long movingSum, Board board) {}

    record Board(Gua upper, Gua lower, int movingLine, Gua huUpper, Gua huLower, Gua bianUpper, Gua bianLower, boolean huFromBian) {
        boolean yongLower() { return movingLine <= 3; }
        String tiPosition() { return yongLower() ? "UPPER" : "LOWER"; }
        String yongPosition() { return yongLower() ? "LOWER" : "UPPER"; }
        Gua ti() { return yongLower() ? upper : lower; }
        Gua yong() { return yongLower() ? lower : upper; }
        Gua huTi() { return yongLower() ? huUpper : huLower; }
        Gua huYong() { return yongLower() ? huLower : huUpper; }
        Gua bianGua() { return yongLower() ? bianLower : bianUpper; }
    }

    private final MeihuaRuleSet s;
    MeihuaCaster(MeihuaRuleSet s) { this.s = s; }

    Cast cast(String methodId, Map<String, ?> inputs) {
        CastMethod m = s.methods.get(methodId);
        if (m == null) throw ApiException.invalid("method", "不支持的起卦法");
        Map<String, Object> env = new HashMap<>(inputs);
        for (int i = 0; i < m.reject().size(); i++)
            if (m.reject().get(i).test(env)) throw ApiException.invalid("method", m.rejectReasons().get(i));
        if (m.splitFrom() != null) {
            Object v = env.get(m.splitFrom());
            if (v instanceof Number n) {
                long c = n.longValue();
                env.put("upperPartCount", c / 2);
                env.put("lowerPartCount", c - c / 2);
            } else if (v instanceof List<?> l) {
                List<Long> vals = l.stream().map(x -> m.splitMap() == null ? num(x) : num(m.splitMap().get(String.valueOf(x)))).toList();
                int k = vals.size() / 2;
                env.put("upperPartSum", vals.subList(0, k).stream().mapToLong(Long::longValue).sum());
                env.put("lowerPartSum", vals.subList(k, vals.size()).stream().mapToLong(Long::longValue).sum());
            }
        }
        long[] u = eval(m.upper(), env), l = eval(m.lower(), env);
        env.put("upperTrigramNum", u[1]);
        env.put("lowerTrigramNum", l[1]);
        long[] mv = eval(m.moving(), env);
        return new Cast(m, u[0], l[0], mv[0], board((int) u[1], (int) l[1], (int) mv[1]));
    }

    private static long num(Object o) {
        if (!(o instanceof Number n) || n.longValue() < 1) throw ApiException.invalid("method", "起卦之数须为正整数");
        return n.longValue();
    }

    private long[] eval(Formula f, Map<String, Object> env) {
        String code;
        switch (f.op()) {
            case "SUM_MOD" -> {
                long sum = 0;
                for (String t : f.terms()) sum += num(env.get(t));
                long r = sum % f.modulus();
                return new long[]{sum, r == 0 ? f.zeroAs() : r};
            }
            case "CONST" -> code = f.constant();
            default -> {
                String in = String.valueOf(env.get(f.input()));
                code = f.table().equals("identity") ? in : s.lookups.get(f.table()).get(in);
            }
        }
        Gua g = code == null ? null : s.byCode.get(code);
        if (g == null) throw ApiException.invalid(f.input(), "无法据此取卦");
        return new long[]{g.number(), g.number()};
    }

    Board board(int upper, int lower, int moving) {
        Gua u = s.gua(upper), l = s.gua(lower);
        String ben = l.binary() + u.binary();
        StringBuilder sb = new StringBuilder(ben);
        sb.setCharAt(moving - 1, ben.charAt(moving - 1) == '1' ? '0' : '1');
        String bian = sb.toString();
        // 乾坤无互，互其变卦（仅纯乾、纯坤）
        boolean ex = u == l && (u.code().equals("QIAN") || u.code().equals("KUN"));
        String base = ex ? bian : ben;
        return new Board(u, l, moving, bits(base, 3), bits(base, 2), bits(bian, 4), bits(bian, 1), ex);
    }

    private Gua bits(String lines, int from) { return s.byBinary.get(lines.substring(from - 1, from + 2)); }
}
