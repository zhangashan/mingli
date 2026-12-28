package com.foresight.engine.qiongtong;

import com.foresight.dto.Chart;

import java.util.*;

import static com.foresight.engine.qiongtong.QtTables.*;

/** 调候求值用的原局视图：透干集合 R、地支集合 B、藏干集合 H、五行计数 E。 */
public final class QtChart {
    final String[] gan = new String[4];
    final String[] zhi = new String[4];
    final String dayStem;
    final String monthBranch;
    final List<String> revealed = new ArrayList<>();
    final List<String> branches = new ArrayList<>();
    final Set<String> hidden = new HashSet<>();
    final Map<String, Integer> elements = new HashMap<>();
    final String strength;
    final String monthHalf;

    public QtChart(String year, String month, String day, String hour, String strength, String monthHalf) {
        String[] ps = {year, month, day, hour};
        for (int i = 0; i < 4; i++) {
            if (ps[i] == null) continue;
            gan[i] = ps[i].substring(0, 1);
            zhi[i] = ps[i].substring(1);
            if (i != 2) {
                revealed.add(gan[i]);
                elements.merge(element(gan[i]), 1, Integer::sum);
            }
            branches.add(zhi[i]);
            hidden.addAll(HIDDEN.get(zhi[i]));
            elements.merge(element(mainStem(zhi[i])), 1, Integer::sum);
        }
        dayStem = gan[2];
        monthBranch = zhi[1];
        this.strength = strength;
        this.monthHalf = monthHalf;
    }

    public static QtChart of(Chart c, String monthHalf) {
        Chart.Pillars p = c.pillars();
        String s = c.features() == null ? null : c.features().dayMasterStrength();
        return new QtChart(p.year().ganZhi(), p.month().ganZhi(), p.day().ganZhi(),
                p.hour() == null ? null : p.hour().ganZhi(), s, monthHalf);
    }

    boolean revealed(String g) { return revealed.contains(g); }
    boolean present(String g) { return revealed.contains(g) || hidden.contains(g); }
    int count(String g) { return Collections.frequency(revealed, g); }
    int elementCount(String e) { return elements.getOrDefault(e, 0); }

    boolean rooted(String g) {
        String e = element(g);
        for (String h : hidden) if (element(h).equals(e)) return true;
        return false;
    }

    boolean combo(String name) {
        Set<String> bs = new HashSet<>(branches);
        if (name.equals("土局")) {
            int n = 0;
            for (String b : COMBOS.get(name).get(0)) if (bs.contains(b)) n++;
            return n >= 3;
        }
        for (List<String> c : COMBOS.get(name)) if (bs.containsAll(c)) return true;
        return false;
    }

    boolean anyStem(String g) {
        for (String x : gan) if (g.equals(x)) return true;
        return false;
    }

    List<Integer> revealedAt(String g) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) if (i != 2 && g.equals(gan[i])) out.add(i);
        return out;
    }

    List<Integer> hiddenAt(String g) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) if (zhi[i] != null && HIDDEN.get(zhi[i]).contains(g)) out.add(i);
        return out;
    }
}
