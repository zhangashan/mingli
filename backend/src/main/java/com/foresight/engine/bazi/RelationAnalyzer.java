package com.foresight.engine.bazi;

import com.foresight.dto.Chart.RelationInfo;
import java.util.*;

/** 刑冲会合与解救 (feature-engine-v2-spec §4). */
public final class RelationAnalyzer {
    private RelationAnalyzer() {}

    public record Pair(String type, int a, int b, boolean resolved) {}
    public record Frame(String type, int[] members, String element, boolean broken) {}

    public static final class Analysis {
        public final List<RelationInfo> relations = new ArrayList<>();
        public final List<Pair> stemCombines = new ArrayList<>();
        public final List<Pair> branchPairs = new ArrayList<>();
        public final List<Frame> frames = new ArrayList<>();
        public final boolean[] bound;
        public int dayMasterPartner = -1;

        Analysis(int n) { bound = new boolean[n]; }

        public List<Frame> formed() { return frames.stream().filter(f -> !f.broken()).toList(); }

        public boolean has(String type, int i) {
            return branchPairs.stream().anyMatch(p -> p.type().equals(type) && !p.resolved() && (p.a() == i || p.b() == i));
        }
    }

    public static String transformElement(String a) {
        return switch (a) {
            case "甲", "己" -> "EARTH";
            case "乙", "庚" -> "METAL";
            case "丙", "辛" -> "WATER";
            case "丁", "壬" -> "WOOD";
            case "戊", "癸" -> "FIRE";
            default -> null;
        };
    }

    /** positions are year/month/day/hour; ganZhi aligned with positions. */
    public static List<RelationInfo> analyze(BaziTables t, List<String> positions, List<String> ganZhi) {
        return analyzeFull(t, positions, ganZhi).relations;
    }

    public static Analysis analyzeFull(BaziTables t, List<String> positions, List<String> ganZhi) {
        int n = positions.size();
        Analysis out = new Analysis(n);
        String[] g = new String[n], z = new String[n];
        for (int i = 0; i < n; i++) { g[i] = ganZhi.get(i).substring(0, 1); z[i] = ganZhi.get(i).substring(1); }
        int day = positions.indexOf("day");

        // 天干五合：仅相邻
        List<int[]> cand = new ArrayList<>();
        for (int i = 0; i + 1 < n; i++) if (t.paired("HE", g[i], g[i + 1])) cand.add(new int[]{i, i + 1});
        int[] deg = new int[n];
        for (int[] c : cand) { deg[c[0]]++; deg[c[1]]++; }
        Set<Integer> dropped = new HashSet<>();
        for (int k = 0; k < n; k++) {
            if (deg[k] < 2) continue;
            List<Integer> idx = new ArrayList<>();
            for (int x = 0; x < cand.size(); x++) if (cand.get(x)[0] == k || cand.get(x)[1] == k) idx.add(x);
            List<Integer> rooted = new ArrayList<>();
            for (int x : idx) {
                int other = cand.get(x)[0] == k ? cand.get(x)[1] : cand.get(x)[0];
                if (stemRooted(t, g[other], z)) rooted.add(x);
            }
            for (int x : idx) if (rooted.size() != 1 || rooted.get(0) != x) dropped.add(x);
        }
        for (int x = 0; x < cand.size(); x++) {
            int a = cand.get(x)[0], b = cand.get(x)[1];
            boolean involvesDay = a == day || b == day;
            if (involvesDay && out.dayMasterPartner < 0) out.dayMasterPartner = a == day ? b : a;
            if (dropped.contains(x)) continue;
            if (involvesDay) out.dayMasterPartner = a == day ? b : a;
            out.stemCombines.add(new Pair("HE", a, b, false));
            out.relations.add(new RelationInfo("HE", List.of(positions.get(a), positions.get(b)), List.of(g[a], g[b]), false));
            if (!involvesDay) { out.bound[a] = true; out.bound[b] = true; }
        }

        // 三合、三会
        for (String type : List.of("SANHE", "SANHUI")) {
            for (List<String> group : t.relations(type)) {
                int[] mem = new int[3];
                int found = 0;
                for (int k = 0; k < 3; k++) {
                    mem[k] = -1;
                    for (int i = 0; i < n; i++) if (z[i].equals(group.get(k))) {
                        if (mem[k] < 0) { mem[k] = i; found++; }
                        else if (positions.get(i).equals("month")) mem[k] = i;
                    }
                }
                String element = t.element(group.get(1));
                if (found == 3) {
                    int peak = mem[1];
                    boolean broken = false;
                    for (int i = 0; i < n; i++) {
                        if (Math.abs(i - peak) == 1 && i != mem[0] && i != mem[2] && t.paired("CHONG", z[i], z[peak])) broken = true;
                    }
                    out.frames.add(new Frame(type, mem, element, broken));
                }
            }
        }

        List<int[]> tight = new ArrayList<>();
        for (int i = 0; i + 1 < n; i++) if (t.paired("LIUHE", z[i], z[i + 1])) tight.add(new int[]{i, i + 1});

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                List<String> pos = List.of(positions.get(i), positions.get(j));
                List<String> mem = List.of(z[i], z[j]);
                if (t.paired("LIUHE", z[i], z[j])) {
                    boolean near = j - i == 1;
                    out.branchPairs.add(new Pair(near ? "LIUHE" : "LIUHE_FAR", i, j, false));
                    out.relations.add(new RelationInfo("LIUHE", pos, mem, false));
                }
                for (String type : List.of("CHONG", "XING", "HAI")) {
                    if (!t.paired(type, z[i], z[j])) continue;
                    boolean resolved = rescued(i, j, tight, out) || rescued(j, i, tight, out);
                    out.branchPairs.add(new Pair(type, i, j, resolved));
                    out.relations.add(new RelationInfo(type, pos, mem, resolved));
                }
            }
        }
        for (Frame f : out.frames) {
            List<String> pos = new ArrayList<>(), mem = new ArrayList<>();
            for (int i : f.members()) { pos.add(positions.get(i)); mem.add(z[i]); }
            out.relations.add(new RelationInfo(f.type(), pos, mem, f.broken()));
        }
        return out;
    }

    private static boolean rescued(int self, int other, List<int[]> tight, Analysis out) {
        for (int[] p : tight) {
            if ((p[0] == self && p[1] != other) || (p[1] == self && p[0] != other)) return true;
        }
        for (Frame f : out.formed()) {
            boolean inSelf = false, inOther = false;
            for (int m : f.members()) { if (m == self) inSelf = true; if (m == other) inOther = true; }
            if (inSelf && !inOther) return true;
        }
        return false;
    }

    private static boolean stemRooted(BaziTables t, String gan, String[] z) {
        String e = t.element(gan);
        for (String b : z) for (BaziTables.Hidden h : t.hidden(b)) if (t.element(h.gan()).equals(e)) return true;
        return false;
    }
}
