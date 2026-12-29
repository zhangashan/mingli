package com.foresight.engine.liuyao;

import com.foresight.dto.Liuyao.*;

import java.util.*;

import static com.foresight.engine.liuyao.Gz.*;

/** 按 zhuanggua_spec.json 装出的一卦。 */
final class Board {
    /** 三爻卦，bits 自下而上（最低位为初爻）。 */
    record Tri(int number, String name, int bits, int elem, int inStem, int outStem, int[] branches, Trigram view) {}

    record Gua(String id, String fullName, String shortName, int bits, Tri up, Tri lo, Tri palace, int role, String roleName,
               int shi, int ying, HexagramInfo info) {
        int bit(int p) { return (bits >> (p - 1)) & 1; }
        int stem(int p) { return p <= 3 ? lo.inStem() : up.outStem(); }
        int branch(int p) { return p <= 3 ? lo.branches()[p - 1] : up.branches()[p - 1]; }
        int elem() { return palace.elem(); }
        boolean youhun() { return role == 7; }
        boolean guihun() { return role == 8; }
        boolean pure() { return role == 1; }
        boolean liuchong() { for (int p = 1; p <= 3; p++) if (!isChong(branch(p), branch(p + 3))) return false; return true; }
        boolean liuhe() { for (int p = 1; p <= 3; p++) if (!isHe(branch(p), branch(p + 3))) return false; return true; }
        String chonghe() { return liuchong() ? "六冲" : liuhe() ? "六合" : null; }
        Tri part(int p) { return p <= 3 ? lo : up; }
    }

    static final List<String> CHANGE = List.of("化比和", "化泄", "化耗", "回头克", "回头生");
    static final List<String> FEIFU = List.of("飞伏比和", "飞生伏", "飞克伏", "伏克飞", "伏生飞");

    /** 一爻（本卦爻、变爻或伏神）。 */
    static final class Line {
        int pos, value, yy, stem, b, e, q, spirit;
        boolean moving, shi, ying, kong, po, andong, ripo, linM, linD, heD, chongD, heM, hidden;
        int mDelta, dDelta;
        Line to;   // 本位变爻
        Line fei;  // 伏神对应的飞神
        final List<String> rel = new ArrayList<>();
        final List<Tomb> tombs = new ArrayList<>();
        String qinName() { return LIUQIN.get(q); }
        boolean rel(String r) { return rel.contains(r); }
        boolean broken() { return po || ripo; }
        boolean inSeason() { return mDelta <= 1; }
        boolean dayHelps() { return dDelta <= 1; }
    }

    record Group(Sanhe view, int e, int[] bs, boolean formed) {
        boolean has(int b) { return bs[0] == b || bs[1] == b || bs[2] == b; }
    }

    final LiuyaoRuleSet set;
    final int m, dg, d, k1, k2;
    final int[] values;
    final Gua g, c;
    final Line[] l = new Line[6];
    /** 变卦六爻，无动爻时为 null。 */
    final Line[] changed;
    final List<Line> fu = new ArrayList<>();
    final List<Integer> moves = new ArrayList<>();
    final List<MovingAction> actions = new ArrayList<>();
    final List<Tomb> tombs = new ArrayList<>();
    final List<Group> sanhe = new ArrayList<>();
    final List<Yin> yin = new ArrayList<>();
    final String transition;
    final int guaShen;
    final List<Integer> guaShenPos = new ArrayList<>();

    Board(LiuyaoRuleSet set, int[] values, int month, int dayStem, int dayBranch) {
        this.set = set; this.values = values; m = month; dg = dayStem; d = dayBranch;
        int off = xunOffset(dg, d);
        k1 = (off + 10) % 12; k2 = (off + 11) % 12;
        int bits = 0, next = 0;
        for (int i = 0; i < 6; i++) {
            int v = values[i], y = v & 1;
            boolean mv = v == 6 || v == 9;
            bits |= y << i;
            next |= (mv ? 1 - y : y) << i;
            if (mv) moves.add(i + 1);
        }
        g = set.gua[bits];
        c = moves.isEmpty() ? null : set.gua[next];
        changed = c == null ? null : new Line[6];
        Set<Integer> seen = new HashSet<>();
        for (int p = 1; p <= 6; p++) {
            int v = values[p - 1];
            boolean mv = v == 6 || v == 9;
            Line x = line(g, p, mv);
            x.value = v;
            l[p - 1] = x;
            seen.add(x.q);
            if (c != null) {
                changed[p - 1] = line(c, p, mv);
                if (mv) {
                    x.to = changed[p - 1];
                    tag(x);
                }
            }
        }
        Gua head = set.gua[g.palace().bits() * 9];
        for (int p = 1; p <= 6; p++) {
            if (seen.contains(qin(g.elem(), elem(head.branch(p))))) continue;
            Line f = line(head, p, false);
            f.hidden = true; f.shi = false; f.ying = false; f.andong = false; f.ripo = false;
            f.fei = l[p - 1];
            fu.add(f);
        }
        guaShen = ((g.bit(g.shi()) == 1 ? 0 : 6) + g.shi() - 1) % 12;
        for (Line x : l) if (x.b == guaShen) guaShenPos.add(x.pos);
        for (int p : moves) for (Line t : l) {
            if (t.pos == p) continue;
            Line x = at(p);
            List<String> r = new ArrayList<>();
            if (gen(x.e, t.e)) r.add("生");
            if (ctl(x.e, t.e)) r.add("克");
            if (isHe(x.b, t.b)) r.add("合");
            if (isChong(x.b, t.b)) r.add("冲");
            if (!r.isEmpty()) actions.add(new MovingAction(p, t.pos, t.moving, List.copyOf(r)));
        }
        for (Line x : l) markTombs(x);
        findSanhe();
        String tr = null;
        if (c != null) {
            for (int s = 1; s <= 4; s += 3) {
                Tri a = g.part(s), z = c.part(s);
                if (a == z) continue;
                boolean chg = true, same = true;
                for (int p = s; p < s + 3; p++) {
                    chg &= isChong(g.branch(p), c.branch(p));
                    same &= g.branch(p) == c.branch(p);
                }
                if (chg || same) yin.add(new Yin(s == 1 ? "内卦" : "外卦", chg ? "卦反吟" : "卦伏吟", a.name(), z.name()));
            }
            if (g.chonghe() != null && c.chonghe() != null) tr = g.chonghe() + "变" + c.chonghe();
        }
        transition = tr;
    }

    Line at(int p) { return l[p - 1]; }
    Line shi() { return at(g.shi()); }
    Line ying() { return at(g.ying()); }
    boolean kong(int b) { return b == k1 || b == k2; }
    boolean yuepo(int b) { return isChong(m, b); }

    private Line line(Gua src, int p, boolean mv) {
        Line x = new Line();
        x.pos = p; x.yy = src.bit(p); x.stem = src.stem(p); x.b = src.branch(p); x.e = elem(x.b);
        x.q = qin(g.elem(), x.e);
        x.spirit = (SPIRIT_START[dg] + p - 1) % 6;
        x.moving = mv;
        x.shi = p == src.shi(); x.ying = p == src.ying();
        x.mDelta = delta(elem(m), x.e); x.dDelta = delta(elem(d), x.e);
        x.linM = x.b == m; x.linD = x.b == d; x.heM = isHe(m, x.b); x.heD = isHe(d, x.b); x.chongD = isChong(d, x.b);
        x.kong = kong(x.b); x.po = yuepo(x.b);
        if (!mv && x.chongD) { x.andong = x.inSeason(); x.ripo = !x.inSeason(); }
        return x;
    }

    private static void tag(Line x) {
        int a = x.b, z = x.to.b;
        List<String> r = x.rel;
        r.add(CHANGE.get(delta(x.e, x.to.e)));
        if (jin(a, z)) r.add("化进神");
        if (jin(z, a)) r.add("化退神");
        if (isHe(a, z)) r.add("化合");
        if (isChong(a, z)) { r.add("化冲"); r.add("爻反吟"); }
        if (a == z) r.add("爻伏吟");
        int st = stageOf(x.e, z);
        if (st == 0) r.add("化长生");
        if (st == 8 && a != z) r.add("化墓");
        if (st == 9) r.add("化绝");
        if (x.to.kong) r.add("化空");
        if (x.to.po) r.add("化破");
    }

    private void markTombs(Line x) {
        int t = tomb(x.e);
        if (x.b == t) return;
        String note = x.e == 3 ? "金遇丑多论生" : x.e == 4 ? "水遇辰多先论克" : null;
        if (d == t) x.tombs.add(new Tomb(x.pos, "日墓", zhi(t), null, note));
        if (x.moving) {
            if (x.to.b == t) x.tombs.add(new Tomb(x.pos, "化墓", zhi(t), x.pos, note));
        } else if (!x.andong) {
            for (int p : moves) if (at(p).b == t) x.tombs.add(new Tomb(x.pos, "动墓", zhi(t), p, note));
        }
        tombs.addAll(x.tombs);
    }

    private void findSanhe() {
        Set<Integer> dong = new HashSet<>(), pool = new HashSet<>();
        for (int p : moves) { dong.add(at(p).b); pool.add(at(p).b); pool.add(at(p).to.b); }
        for (int[] s : SANHE) {
            int[] bs = {s[0], s[1], s[2]};
            Group probe = new Group(null, s[3], bs, false);
            List<Integer> miss = Arrays.stream(bs).filter(b -> !pool.contains(b)).boxed().toList();
            long lines = moves.stream().filter(p -> probe.has(at(p).b) || probe.has(at(p).to.b)).count();
            if (miss.size() > 1 || lines < 2) continue;
            String st;
            if (miss.isEmpty()) st = Arrays.stream(bs).allMatch(dong::contains) ? "全动三合" : "动变三合";
            else st = miss.get(0) == m || miss.get(0) == d ? "日月补齐三合" : "虚一待用";
            sanhe.add(new Group(new Sanhe(wx(s[3]), st, List.of(zhi(bs[0]), zhi(bs[1]), zhi(bs[2])),
                    miss.isEmpty() ? null : zhi(miss.get(0))), s[3], bs, !st.equals("虚一待用")));
        }
    }

    String guaShenStatus() { return List.of("不上卦", "单现", "双现").get(guaShenPos.size()); }

    List<Integer> where(java.util.function.Predicate<Line> f) {
        return Arrays.stream(l).filter(f).map(x -> x.pos).toList();
    }
}
