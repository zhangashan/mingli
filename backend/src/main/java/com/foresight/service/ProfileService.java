package com.foresight.service;

import com.foresight.config.JsonCodec;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.bazi.ChartEngine;
import com.foresight.entity.BaziProfile;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.BaziProfileRepository;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class ProfileService {
    private final BaziProfileRepository repo;
    private final UserRepository users;
    private final ChartService charts;
    private final JsonCodec json;
    private final int maxPerOwner;
    private final org.springframework.jdbc.core.JdbcTemplate db;

    static final int DEFAULT_MAX_PER_OWNER = 200;

    @org.springframework.beans.factory.annotation.Autowired
    public ProfileService(BaziProfileRepository repo, UserRepository users, ChartService charts, JsonCodec json,
                          @org.springframework.beans.factory.annotation.Value("${app.profiles.max-per-owner:200}") int maxPerOwner,
                          org.springframework.jdbc.core.JdbcTemplate db) {
        this.db = db;
        this.repo = repo; this.users = users; this.charts = charts; this.json = json;
        this.maxPerOwner = maxPerOwner <= 0 ? DEFAULT_MAX_PER_OWNER : maxPerOwner;
    }

    public ProfileService(BaziProfileRepository repo, UserRepository users, ChartService charts, JsonCodec json) {
        this(repo, users, charts, json, DEFAULT_MAX_PER_OWNER, null);
    }

    @Transactional(readOnly = true)
    public PageResult<Responses.Profile> list(Caller c, String keyword, Integer page, Integer size) {
        c.requireOwner();
        if (keyword != null && keyword.trim().length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
        var pr = Paging.of(page, size, Sort.by(Sort.Order.desc("isDefault"), Sort.Order.desc("updatedAt"), Sort.Order.desc("id")));
        Page<BaziProfile> res = repo.findAll((root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(c.isUser() ? cb.equal(root.get("userId"), c.userId()) : cb.equal(root.get("guestSessionId"), c.guestId()));
            if (keyword != null && !keyword.isBlank()) {
                String k = "%" + keyword.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                ps.add(cb.or(cb.like(root.get("name"), k, '!'), cb.like(root.get("remark"), k, '!')));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        }, pr);
        return new PageResult<>(res.getContent().stream().map(this::toDto).toList(), pr.getPageNumber() + 1, pr.getPageSize(), res.getTotalElements());
    }

    @Transactional
    public Responses.Profile create(Caller c, Requests.ProfileUpsert req) {
        c.requireOwner();
        long saved = c.isUser() ? repo.countByUserId(c.userId()) : repo.countByGuestSessionId(c.guestId());
        if (saved >= maxPerOwner) throw new ApiException(ErrorCode.PROFILE_LIMIT, "命盘档案最多保存 " + maxPerOwner + " 条，请先删除不用的档案");
        BaziProfile p = new BaziProfile();
        p.setUserId(c.userId());
        p.setGuestSessionId(c.guestId());
        p.setCreatedAt(Times.now());
        apply(c, p, req);
        return toDto(repo.save(p));
    }

    @Transactional(readOnly = true)
    public Responses.ProfileDetail get(Caller c, Long id) {
        BaziProfile p = owned(c, id);
        return new Responses.ProfileDetail(toDto(p), chartOf(p));
    }

    @Transactional
    public Responses.Profile update(Caller c, Long id, Requests.ProfileUpsert req) {
        BaziProfile p = owned(c, id);
        apply(c, p, req);
        return toDto(p);
    }

    @Transactional
    public void delete(Caller c, Long id) {
        BaziProfile p = owned(c, id);
        if (p.getIsDefault() && c.isUser()) users.findById(c.userId()).ifPresent(u -> u.setDefaultProfileId(null));
        if (db != null) db.update("delete from user_notes where target_type = 'PROFILE' and target_id = ?", p.getId());
        repo.delete(p);
    }

    @Transactional
    public Responses.Profile setDefault(Caller c, Long id) {
        Long uid = c.requireUser();
        BaziProfile p = owned(c, id);
        for (BaziProfile other : repo.findByUserIdAndIsDefaultTrue(uid)) other.setIsDefault(false);
        p.setIsDefault(true);
        p.setRelation(Relation.SELF);
        p.setUpdatedAt(Times.now());
        User u = users.findById(uid).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        u.setDefaultProfileId(p.getId());
        return toDto(p);
    }

    public BaziProfile owned(Caller c, Long id) {
        c.requireOwner();
        BaziProfile p = repo.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "档案不存在"));
        c.checkOwner(p.getUserId(), p.getGuestSessionId());
        return p;
    }

    private void apply(Caller c, BaziProfile p, Requests.ProfileUpsert req) {
        ChartService.Computed r = charts.compute(req.birth(), charts.options(c, req.options()));
        BirthInput b = r.birth();
        ChartOptions o = r.options();
        Chart ch = r.chart();
        p.setName(req.name().trim());
        if (p.getIsDefault()) p.setRelation(Relation.SELF);
        else p.setRelation(req.relation() == null ? Relation.OTHER : req.relation());
        p.setRemark(req.remark());
        p.setGender(b.gender());
        p.setCalendarType(b.calendarType());
        p.setSolarDate(b.solarDate() == null ? null : LocalDate.parse(b.solarDate()));
        p.setLunarYear(b.lunarYear());
        p.setLunarMonth(b.lunarMonth());
        p.setLunarDay(b.lunarDay());
        p.setLunarLeapMonth(b.leap());
        p.setBirthTime(b.birthTime() == null ? null : LocalTime.parse(b.birthTime()));
        p.setHourUnknown(b.unknownHour());
        p.setBirthYear(b.birthYear());
        p.setInputPillars(b.pillars() == null ? null : Stream.of(b.pillars().year(), b.pillars().month(), b.pillars().day(), b.pillars().hour())
                .filter(Objects::nonNull).collect(Collectors.joining(" ")));
        p.setTrueSolarTime(o.solar());
        Birthplace bp = o.birthplace();
        p.setBirthplaceCode(bp == null ? null : bp.code());
        p.setBirthplaceName(bp == null ? null : bp.name());
        p.setLongitude(bp == null ? null : BigDecimal.valueOf(bp.longitude()));
        p.setChildrenSchool(o.school());
        p.setYearPillar(ch.pillars().year().ganZhi());
        p.setMonthPillar(ch.pillars().month().ganZhi());
        p.setDayPillar(ch.pillars().day().ganZhi());
        p.setHourPillar(ch.pillars().hour() == null ? null : ch.pillars().hour().ganZhi());
        p.setSolarDatetime(ChartEngine.solarDateTime(ch));
        p.setChartJson(json.write(ch));
        p.setUpdatedAt(Times.now());
    }

    public BirthInput birthOf(BaziProfile p) {
        BirthInput.PillarInput pi = null;
        if (p.getInputPillars() != null) {
            String[] s = p.getInputPillars().split(" ");
            pi = new BirthInput.PillarInput(s[0], s[1], s[2], s.length > 3 ? s[3] : null);
        }
        return new BirthInput(p.getCalendarType(), p.getGender(), p.getSolarDate() == null ? null : p.getSolarDate().toString(),
                p.getLunarYear(), p.getLunarMonth(), p.getLunarDay(), p.getLunarLeapMonth(), Times.hhmm(p.getBirthTime()),
                p.getHourUnknown(), pi, p.getBirthYear());
    }

    public ChartOptions optionsOf(BaziProfile p) {
        Birthplace bp = p.getLongitude() == null ? null : new Birthplace(p.getBirthplaceCode(), p.getBirthplaceName(), p.getLongitude().doubleValue());
        return new ChartOptions(p.getTrueSolarTime(), bp, p.getChildrenSchool());
    }

    public Chart chartOf(BaziProfile p) { return json.read(p.getChartJson(), Chart.class); }

    public String pillarsText(BaziProfile p) {
        return Stream.of(p.getYearPillar(), p.getMonthPillar(), p.getDayPillar(), p.getHourPillar()).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }

    public Responses.Profile toDto(BaziProfile p) {
        BirthInput b = birthOf(p);
        return new Responses.Profile(p.getId(), p.getName(), p.getRelation(), p.getGender(), b, optionsOf(p), pillarsText(p),
                ChartEngine.birthText(b, chartOf(p)), p.getIsDefault(), p.getRemark(), Times.format(p.getCreatedAt()), Times.format(p.getUpdatedAt()));
    }
}
