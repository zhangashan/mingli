package com.foresight.engine.feature;

import com.foresight.dto.Chart.RelationInfo;
import java.util.*;

/** Flat dotted-path feature bag read by the rule engine. */
public class ChartFeatures {
    private final Map<String, Object> values = new HashMap<>();
    private List<RelationInfo> relations = List.of();

    public Object get(String path) { return values.get(path); }
    public void put(String path, Object v) { values.put(path, v); }
    public List<RelationInfo> relations() { return relations; }
    public void relations(List<RelationInfo> r) { relations = r; }
    public Map<String, Object> values() { return Collections.unmodifiableMap(values); }

    /** 注入《三命通会》柱位、纳音与外格特征（sanming.*）。 */
    public ChartFeatures withSanming(com.foresight.engine.bazi.BaziTables t, com.foresight.dto.Chart chart) {
        SanmingFeatures.inject(this, t, chart);
        return this;
    }

    /** 注入《三命通会》流年补充特征（sanming.year.*）。 */
    public ChartFeatures withSanmingYear(com.foresight.engine.bazi.BaziTables t, String dayGz, String yearGz) {
        SanmingFeatures.injectYear(this, t, dayGz, yearGz);
        return this;
    }

    public ChartFeatures copy() {
        ChartFeatures c = new ChartFeatures();
        c.values.putAll(values);
        c.relations = relations;
        return c;
    }

    public boolean has(String path) { return values.containsKey(path); }
    public boolean bool(String path) { return Boolean.TRUE.equals(values.get(path)); }
    public double num(String path) { Object v = values.get(path); return v instanceof Number n ? n.doubleValue() : 0; }
    public String str(String path) { Object v = values.get(path); return v == null ? null : v.toString(); }
}
