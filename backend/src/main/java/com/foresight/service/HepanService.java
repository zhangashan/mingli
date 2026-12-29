package com.foresight.service;

import com.foresight.dto.Chart;
import com.foresight.dto.ChartOptions;
import com.foresight.dto.Hepan;
import com.foresight.engine.hepan.HepanEngine;
import com.foresight.entity.BaziProfile;
import com.foresight.exception.ApiException;
import com.foresight.security.Caller;
import org.springframework.stereotype.Service;

/** 八字合盘，只读不落库。 */
@Service
public class HepanService {
    private final HepanEngine engine;
    private final ChartService charts;
    private final ProfileService profiles;

    private final com.foresight.admin.ModuleSwitchService modules;

    public HepanService(HepanEngine engine, ChartService charts, ProfileService profiles, com.foresight.admin.ModuleSwitchService modules) {
        this.modules = modules;
        this.engine = engine; this.charts = charts; this.profiles = profiles;
    }

    public Hepan.Result compare(Caller c, Hepan.Request req) {
        return engine.compare(party(c, "A", "partyA", req.partyA()), party(c, "B", "partyB", req.partyB()),
                modules.enabled(com.foresight.admin.ModuleSwitchService.Module.QIONGTONG));
    }

    private Hepan.Party party(Caller c, String side, String field, Hepan.PartyInput in) {
        try {
            BaziProfile p = in.profileId() == null ? null : profiles.owned(c, in.profileId());
            Chart chart;
            if (in.birth() != null) {
                chart = charts.compute(in.birth(), charts.options(c, in.options())).chart();
            } else {
                if (p == null) throw ApiException.invalid("birth", "请提供出生信息或档案");
                ChartOptions o = in.options() == null ? profiles.optionsOf(p) : charts.options(c, in.options());
                chart = charts.compute(profiles.birthOf(p), o).chart();
            }
            return engine.party(side, in.profileId(), p == null ? null : p.getName(), chart);
        } catch (ApiException e) {
            if (e.error().http >= 500) throw e;
            String label = "A".equals(side) ? "甲方" : "乙方";
            throw new ApiException(e.error(), label + "：" + e.getMessage(), e.field() == null ? null : field + "." + e.field());
        }
    }
}
