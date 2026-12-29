package com.foresight.service;

import com.foresight.domain.Times;
import com.foresight.domain.Topic;
import com.foresight.dto.Birthplace;
import com.foresight.dto.Liuyao;
import com.foresight.dto.Meihua;
import com.foresight.dto.Responses;
import com.foresight.dto.Sanming;
import com.foresight.entity.BirthplaceEntity;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.engine.liuyao.LiuyaoEngine;
import com.foresight.engine.meihua.MeihuaEngine;
import com.foresight.engine.sanming.SanmingEngine;
import com.foresight.engine.rule.RuleRepository;
import com.foresight.exception.ApiException;
import com.foresight.repository.BirthplaceRepository;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class MetaService {
    private final BirthplaceRepository repo;
    private final RuleRepository rules;
    private final TiaoHouEngine tiaoHou;
    private final SanmingEngine sanming;
    private final MeihuaEngine meihua;
    private final LiuyaoEngine liuyao;
    private volatile Map<String, BirthplaceEntity> cache;

    public MetaService(BirthplaceRepository repo, RuleRepository rules, TiaoHouEngine tiaoHou,
                       SanmingEngine sanming, MeihuaEngine meihua, LiuyaoEngine liuyao) {
        this.liuyao = liuyao;
        this.meihua = meihua;
        this.sanming = sanming;
        this.repo = repo; this.rules = rules; this.tiaoHou = tiaoHou;
    }

    public List<Responses.TiaoHouCell> tiaoHouMatrix() {
        return tiaoHou.ruleSet().cells().stream().map(c -> new Responses.TiaoHouCell(c.dayStem(), c.monthBranch(), c.monthName(),
                c.primaryStems(), c.secondaryStems(), c.tabooStems())).toList();
    }

    public Responses.RuleVersion tiaoHouVersion() {
        var s = tiaoHou.ruleSet();
        return new Responses.RuleVersion(s.version(), s.rules().size(), Times.format(s.loadedAt()));
    }

    public Meihua.Version meihuaVersion() { return meihua.version(); }
    public List<Meihua.TopicInfo> meihuaTopics() { return meihua.topics(); }
    public List<Meihua.TrigramInfo> meihuaTrigrams() { return meihua.trigrams(); }

    public Liuyao.Version liuyaoVersion() { return liuyao.version(); }
    public List<Liuyao.TopicInfo> liuyaoTopics() { return liuyao.topics(); }
    public Liuyao.Reference liuyaoReference() { return liuyao.reference(); }

    public Sanming.Version sanmingVersion() {
        var s = sanming.ruleSet();
        return new Sanming.Version(s.version(), s.rules().size(), Times.format(s.loadedAt()), s.citationCount(),
                s.modules().stream().map(m -> new Sanming.ModuleCount(m.module(), m.title(), m.integration(), m.form(), m.ruleCount())).toList());
    }

    private Map<String, BirthplaceEntity> all() {
        Map<String, BirthplaceEntity> c = cache;
        if (c == null) {
            c = new LinkedHashMap<>();
            for (BirthplaceEntity e : repo.findAllByOrderBySortOrderAscCodeAsc()) c.put(e.getCode(), e);
            cache = c;
        }
        return c;
    }

    public List<Responses.Province> birthplaces() {
        Map<String, List<Responses.City>> children = new HashMap<>();
        List<BirthplaceEntity> provinces = new ArrayList<>();
        for (BirthplaceEntity e : all().values()) {
            if (e.getParentCode() == null) provinces.add(e);
            else children.computeIfAbsent(e.getParentCode(), k -> new ArrayList<>())
                    .add(new Responses.City(e.getCode(), e.getName(), e.getLongitude() == null ? null : e.getLongitude().doubleValue()));
        }
        return provinces.stream().map(p -> new Responses.Province(p.getCode(), p.getName(), children.getOrDefault(p.getCode(), List.of()))).toList();
    }

    public Birthplace byCode(String code) {
        BirthplaceEntity e = all().get(code);
        if (e == null || e.getLongitude() == null) return null;
        BirthplaceEntity parent = e.getParentCode() == null ? null : all().get(e.getParentCode());
        String name = parent == null || parent.getName().equals(e.getName()) ? e.getName() : parent.getName() + e.getName();
        return new Birthplace(e.getCode(), name, e.getLongitude().doubleValue());
    }

    /** Fill in longitude/name; an explicit longitude wins over the code lookup. */
    public Birthplace resolve(Birthplace b, String field) {
        if (b == null) return null;
        String code = b.code() == null || b.code().isBlank() ? null : b.code();
        if (code != null && code.length() > 12) throw ApiException.invalid(field + ".code", "出生地编码无效");
        Birthplace known = code == null ? null : byCode(code);
        Double lon = b.longitude() != null ? b.longitude() : known == null ? null : known.longitude();
        if (lon == null) throw ApiException.invalid(field, "出生地无效，请选择出生地或提供经度");
        if (lon.isNaN() || lon < -180 || lon > 180) throw ApiException.invalid(field + ".longitude", "经度须在-180到180之间");
        String name = b.name() != null && !b.name().isBlank() ? b.name() : known == null ? null : known.name();
        if (name != null && name.length() > 64) throw ApiException.invalid(field + ".name", "出生地名称过长");
        return new Birthplace(code, name, Math.round(lon * 100) / 100.0);
    }

    public List<Responses.TopicMeta> topics() {
        return Arrays.stream(Topic.values()).map(t -> new Responses.TopicMeta(t, t.label, t.requiresYear, t.supportsSchool)).toList();
    }

    public Responses.RuleVersion ruleVersion() {
        var s = rules.get();
        return new Responses.RuleVersion(s.version(), s.rules().size(), Times.format(s.loadedAt()));
    }
}
