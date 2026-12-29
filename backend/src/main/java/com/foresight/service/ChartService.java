package com.foresight.service;

import com.foresight.domain.ChildrenSchool;
import com.foresight.dto.*;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import org.springframework.stereotype.Service;

@Service
public class ChartService {
    public record Computed(BirthInput birth, ChartOptions options, Chart chart) {}

    private final ChartEngine engine;
    private final MetaService meta;
    private final UserRepository users;

    public ChartService(ChartEngine engine, MetaService meta, UserRepository users) {
        this.engine = engine; this.meta = meta; this.users = users;
    }

    public ChartOptions preferences(User u) {
        Birthplace bp = u.getPrefBirthplaceCode() == null ? null : meta.byCode(u.getPrefBirthplaceCode());
        return new ChartOptions(u.getPrefTrueSolar(), bp, u.getPrefChildrenSchool());
    }

    public ChartOptions options(Caller caller, ChartOptions given) {
        if (given == null) {
            if (caller.isUser()) return users.findById(caller.userId()).map(this::preferences).orElse(ChartOptions.defaults());
            return ChartOptions.defaults();
        }
        return normalize(given, "options");
    }

    public ChartOptions normalize(ChartOptions o, String field) {
        Birthplace bp = meta.resolve(o.birthplace(), field + ".birthplace");
        if (o.solar() && bp == null) throw new ApiException(ErrorCode.BIRTHPLACE_REQUIRED);
        ChildrenSchool school = o.school();
        return new ChartOptions(o.solar(), bp, school);
    }

    /** 测算用：真太阳时未生效时出生地不参与计算，去掉它，使入库内容规范一致。 */
    public Computed canonical(BirthInput birth, ChartOptions options) {
        BirthInput b = engine.normalize(birth);
        boolean applies = options.solar() && !b.unknownHour() && b.calendarType() != com.foresight.domain.CalendarType.PILLARS;
        ChartOptions o = applies ? options : new ChartOptions(false, null, options.school());
        return new Computed(b, o, engine.calculate(b, o));
    }

    public Computed compute(BirthInput birth, ChartOptions options) {
        BirthInput b = engine.normalize(birth);
        return new Computed(b, options, engine.calculate(b, options));
    }
}
