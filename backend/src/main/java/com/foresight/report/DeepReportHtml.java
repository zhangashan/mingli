package com.foresight.report;

import com.foresight.domain.Gender;
import com.foresight.domain.Topic;
import com.foresight.dto.Chart;
import com.foresight.dto.Citation;
import com.foresight.dto.DeepReport;
import com.foresight.dto.Report;
import com.foresight.dto.TiaoHou;
import com.foresight.output.SourceAnonymizer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

/** 深度报告的 XHTML 排版。出生信息只出现在命盘页。 */
final class DeepReportHtml {
    private static final String CSS = load("/report/deep-report.css");
    private static final String[] NUM = {"", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "十一", "十二"};

    private final StringBuilder b = new StringBuilder(64 * 1024);
    private final IntPredicate glyph;

    private DeepReportHtml(IntPredicate glyph) { this.glyph = glyph; }

    static String build(DeepReport r, LocalDate date, IntPredicate glyph) {
        DeepReportHtml h = new DeepReportHtml(glyph);
        h.document(r, date);
        return h.b.toString();
    }

    private static String load(String path) {
        try (InputStream in = DeepReportHtml.class.getResourceAsStream(path)) {
            return new String(Objects.requireNonNull(in, path).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static String num(int i) { return i < NUM.length ? NUM[i] : String.valueOf(i); }
    private static boolean has(String s) { return s != null && !s.isBlank(); }
    private static <T> List<T> list(List<T> l) { return l == null ? List.of() : l; }

    /** 所有动态文字都经此处：清除手机号、替换缺字、XML 转义。 */
    private String e(Object o) {
        if (o == null) return "";
        String s = ReportPrivacy.scrub(o.toString());
        StringBuilder out = new StringBuilder(s.length() + 8);
        s.codePoints().forEach(c -> {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\n' -> out.append("<br/>");
                default -> {
                    if (Character.isWhitespace(c)) out.append(' ');
                    else if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) { }
                    else out.appendCodePoint(glyph.test(c) ? c : '□');
                }
            }
        });
        return out.toString();
    }

    private void raw(String s) { b.append(s); }
    private void el(String tag, String cls, Object text) {
        b.append('<').append(tag);
        if (cls != null && !cls.isEmpty()) b.append(" class=\"").append(cls).append('"');
        b.append('>').append(e(text)).append("</").append(tag).append('>');
    }
    private void p(String cls, String text) { if (has(text)) el("p", cls, text); }

    private void document(DeepReport r, LocalDate date) {
        raw("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><meta charset=\"UTF-8\"/>");
        // 文档标题与书签不含姓名。
        el("title", null, "知微札记 · " + r.title());
        raw("<bookmarks><bookmark name=\"目录\" href=\"#toc\"/><bookmark name=\"命盘\" href=\"#chart\"/>");
        for (DeepReport.Chapter c : r.chapters()) raw("<bookmark name=\"" + e(c.title()) + "\" href=\"#c-" + e(c.key()) + "\"/>");
        raw("</bookmarks><style>" + CSS + "</style></head><body>");

        raw("<div class=\"cover\"><div class=\"cover-in\">");
        el("div", "brand", "知微札记");
        el("div", "seal", "札");
        el("h1", null, r.title());
        raw("<div class=\"rule\"></div>");
        if (has(r.profileName())) el("div", "who", r.profileName());
        el("p", "cover-sub", "传统历法与古籍研习笔记");
        el("p", "cover-sub", "流年：" + r.targetYear() + " 年");
        raw("<div class=\"cover-foot\">");
        p(null, "生成日期：" + date);
        p(null, "zhiweizj.site");
        raw("</div></div></div>");

        raw("<div class=\"page\" id=\"toc\">");
        el("h2", "ch", "目录");
        raw("<table class=\"toc\">");
        toc(1, "命盘", "chart");
        for (int i = 0; i < r.chapters().size(); i++) toc(i + 2, r.chapters().get(i).title(), "c-" + r.chapters().get(i).key());
        raw("</table><div class=\"toc-note\">");
        p(null, "每条结论依次列出规则结论、白话解读与典籍依据（古籍原文及出处）。");
        p(null, "规则库版本：" + r.ruleSetVersion());
        p(null, r.disclaimer());
        raw("</div></div>");

        open("chart", 1, "命盘");
        chart(r);
        raw("</div>");
        for (int i = 0; i < r.chapters().size(); i++) {
            DeepReport.Chapter c = r.chapters().get(i);
            open("c-" + c.key(), i + 2, c.title());
            for (DeepReport.Part part : c.parts()) {
                if (c.parts().size() > 1) el("h3", "part", part.title());
                report(part.report());
            }
            if (i == r.chapters().size() - 1) p("muted", r.disclaimer());
            raw("</div>");
        }
        raw("</body></html>");
    }

    private void toc(int i, String title, String id) {
        String href = " href=\"#" + e(id) + "\"";
        raw("<tr>");
        el("td", "no", num(i));
        raw("<td><a" + href + ">" + e(title) + "</a></td><td class=\"pg\"><a" + href + "></a></td></tr>");
    }

    private void open(String id, int i, String title) {
        raw("<div class=\"page\" id=\"" + e(id) + "\">");
        el("h2", "ch", num(i) + "、" + title);
    }

    private static String time(String t) { return t == null ? null : (t.length() > 16 ? t.substring(0, 16) : t).replace('T', ' '); }
    private static String join(String sep, String... xs) { return Arrays.stream(xs).filter(DeepReportHtml::has).collect(Collectors.joining(sep)); }
    private static String join(List<String> xs) { return xs == null || xs.isEmpty() ? "—" : String.join("、", xs); }

    private void facts(List<String[]> rows) {
        raw("<table class=\"grid\"><colgroup><col style=\"width:16%\"/><col style=\"width:34%\"/><col style=\"width:16%\"/><col style=\"width:34%\"/></colgroup>");
        List<String[]> v = rows.stream().filter(x -> has(x[1])).toList();
        for (int i = 0; i < v.size(); i += 2) {
            raw("<tr>");
            for (int j = i; j < i + 2; j++) {
                el("td", "k", j < v.size() ? v.get(j)[0] : "");
                el("td", "l", j < v.size() ? v.get(j)[1] : "");
            }
            raw("</tr>");
        }
        raw("</table>");
    }
    private static String[] f(String k, String v) { return new String[]{k, v}; }

    private void chart(DeepReport r) {
        Chart c = r.chart();
        Chart.CalendarInfo k = c.calendar();
        List<String[]> rows = new ArrayList<>();
        rows.add(f("姓名", r.profileName()));
        rows.add(f("命造", (c.gender() == Gender.MALE ? "乾造" : "坤造") + (c.threePillarsOnly() ? "（三柱）" : "")));
        rows.add(f("日主", c.dayMaster() + ReportLabels.ELEMENT.getOrDefault(ReportLabels.element(c.dayMaster()), "")));
        rows.add(f("生肖", c.zodiac()));
        if (k != null) {
            rows.add(f("公历", time(k.solarDateTime())));
            rows.add(f("农历", k.lunarText()));
            if (k.trueSolarTimeApplied()) {
                rows.add(f("北京时间", time(k.beijingTime())));
                rows.add(f("真太阳时", time(k.trueSolarDateTime())));
                if (k.birthplace() != null) rows.add(f("出生地", k.birthplace().name()));
            } else if (has(k.beijingTime())) rows.add(f("排盘时间", "按北京时间排盘"));
            if (has(k.lateZiDayPolicy())) rows.add(f("子时口径", "NO_CHANGE".equals(k.lateZiDayPolicy()) ? "晚子时不换日"
                    : "NEXT_DAY".equals(k.lateZiDayPolicy()) ? "晚子时换日" : k.lateZiDayPolicy()));
        }
        facts(rows);

        Chart.Pillar[] ps = {c.pillars().year(), c.pillars().month(), c.pillars().day(), c.pillars().hour()};
        raw("<table class=\"grid\"><tr><th></th>");
        for (String s : new String[]{"年柱", "月柱", "日柱", "时柱"}) el("th", null, s);
        raw("</tr>");
        row("主星", ps, Chart.Pillar::ganTenGod, false);
        row("天干", ps, Chart.Pillar::gan, true);
        row("地支", ps, Chart.Pillar::zhi, true);
        row("藏干", ps, x -> list(x.hiddenStems()).stream().map(h -> h.gan() + " " + h.tenGod()).collect(Collectors.joining("\n")), false);
        row("纳音", ps, Chart.Pillar::naYin, false);
        row("宫分", ps, Chart.Pillar::palace, false);
        raw("</table>");

        Chart.Features ft = c.features();
        if (ft != null) {
            el("h3", "sec", "命局要点");
            List<String[]> m = new ArrayList<>();
            m.add(f("日主强弱", ft.dayMasterStrength() == null ? "待定" : ReportLabels.of(ReportLabels.STRENGTH, ft.dayMasterStrength())
                    + (ft.strengthScore() == null ? "" : "（" + ft.strengthScore() + "）")));
            m.add(f("格局", Objects.requireNonNullElse(ReportLabels.pattern(ft.pattern()), "待定")));
            m.add(f("用神", has(ft.usefulGod()) ? ft.usefulGod() : "待定"));
            Chart.MonthCommand mc = c.monthCommand();
            if (mc != null) {
                m.add(f("月令", mc.monthZhi() + "月" + (has(mc.rulingStem()) ? " · " + mc.rulingStem() + "司令" : "")));
                if (has(mc.solarTerm())) m.add(f("节气", mc.solarTerm() + (mc.daysAfterTerm() == null ? "" : "后 " + mc.daysAfterTerm() + " 天")));
            }
            m.add(f("喜神", join(ft.favorable())));
            m.add(f("忌神", join(ft.unfavorable())));
            facts(m);
            if (!list(ft.relations()).isEmpty()) p(null, "干支关系：" + ft.relations().stream().map(x ->
                    ReportLabels.of(ReportLabels.RELATION, x.type()) + " " + String.join("", list(x.members())) + "（"
                            + list(x.positions()).stream().map(ReportLabels::position).collect(Collectors.joining("·"))
                            + (x.resolved() ? " · 已解" : "") + "）").collect(Collectors.joining("；")));
        }
        Chart.Luck luck = c.luck();
        if (luck != null && !list(luck.decades()).isEmpty()) {
            el("h3", "sec", "大运（" + ("FORWARD".equals(luck.direction()) ? "顺排" : "逆排") + "）");
            p("muted", join(" · ", has(luck.startAgeText()) ? "起运：出生后 " + luck.startAgeText() : null,
                    has(luck.startDateTime()) ? "交运 " + time(luck.startDateTime()) : null));
            raw("<table class=\"grid\">");
            luckRow(luck.decades(), d -> d.startYear() == null ? "—" : String.valueOf(d.startYear()), null);
            luckRow(luck.decades(), Chart.Decade::ganZhi, "mid");
            luckRow(luck.decades(), Chart.Decade::ganTenGod, null);
            luckRow(luck.decades(), d -> d.startAge() == null ? "—" : d.startAge() + "岁起", null);
            raw("</table>");
        }
    }

    private void row(String label, Chart.Pillar[] ps, Function<Chart.Pillar, String> get, boolean big) {
        raw("<tr>");
        el("td", "k", label);
        for (Chart.Pillar x : ps) {
            String v = x == null ? null : get.apply(x);
            el("td", big ? "big " + ReportLabels.element(v) : null, has(v) ? v : "—");
        }
        raw("</tr>");
    }

    private <T> void luckRow(List<T> ds, Function<T, String> get, String cls) {
        raw("<tr>");
        for (T d : ds) el("td", cls, get.apply(d));
        raw("</tr>");
    }

    private void report(Report r) {
        raw("<div class=\"summary\">");
        Report.YearInfo y = r.yearInfo();
        if (y != null) p(null, y.year() + " 年 " + y.ganZhi() + (y.decade() == null ? "" : " · 所在大运 " + y.decade().ganZhi()
                + paren(ReportLabels.range(y.decade().startYear(), y.decade().endYear(), ""))));
        Report.DecadeInfo d = r.decadeInfo();
        if (d != null) p(null, join(" · ", "第" + num(d.index()) + "步大运 " + d.ganZhi(),
                ReportLabels.range(d.startYear(), d.endYear(), ""), ReportLabels.range(d.startAge(), d.endAge(), "岁")));
        if (r.summary() != null) {
            if (has(r.summary().level())) p("notice", "走势：" + ReportLabels.of(ReportLabels.LEVEL, r.summary().level()));
            p(null, r.summary().text());
        }
        for (String n : list(r.notices())) if (r.summary() == null || !n.equals(r.summary().text())) p("notice", n);
        raw("</div>");

        if (r.tiaoHou() != null) tiaoHou(r.tiaoHou());
        if (d != null && !list(d.trend()).isEmpty()) {
            el("h3", "sec", "各步大运走势");
            raw("<table class=\"grid\">");
            luckRow(d.trend(), t -> "第" + num(t.index()) + "步", "k");
            luckRow(d.trend(), Report.DecadeTrend::ganZhi, "mid");
            luckRow(d.trend(), t -> { String s = ReportLabels.range(t.startYear(), t.endYear(), ""); return s.isEmpty() ? ReportLabels.range(t.startAge(), t.endAge(), "岁") : s; }, null);
            luckRow(d.trend(), t -> has(t.level()) ? ReportLabels.of(ReportLabels.LEVEL, t.level()) : "—", null);
            raw("</table>");
        }
        if (y != null && !list(y.trend()).isEmpty()) {
            el("h3", "sec", "近年流年");
            raw("<table class=\"grid\">");
            luckRow(y.trend(), t -> String.valueOf(t.year()), "k");
            luckRow(y.trend(), Report.Trend::ganZhi, "mid");
            luckRow(y.trend(), t -> has(t.level()) ? ReportLabels.of(ReportLabels.LEVEL, t.level()) : "—", null);
            raw("</table>");
        }
        Map<String, String> titles = new HashMap<>();
        for (Report.Section s : list(r.sections())) for (Report.Conclusion c : list(s.conclusions())) titles.put(c.ruleId(), c.title());
        for (Report.Section s : list(r.sections())) {
            if (list(s.conclusions()).isEmpty()) continue;
            el("h3", "sec", s.title());
            for (Report.Conclusion c : s.conclusions()) if (!Boolean.TRUE.equals(c.alternative())) conclusion(r, c, null);
            for (Report.Conclusion c : s.conclusions()) if (Boolean.TRUE.equals(c.alternative()))
                conclusion(r, c, "古法另说（与子平正格口径有异）" + (titles.containsKey(c.alternativeOf()) ? " · 对应子平结论：" + titles.get(c.alternativeOf()) : ""));
        }
        if (r.topic() == Topic.TIAO_HOU) p("muted", "依据《穷通宝鉴》调候取用法生成，独立于子平格局与扶抑 · 规则库 v" + r.ruleSetVersion());
    }

    private static String paren(String s) { return s.isEmpty() ? "" : "（" + s + "）"; }

    private void conclusion(Report r, Report.Conclusion c, String alt) {
        String pol = c.polarity() != null && ReportLabels.POLARITY.containsKey(c.polarity()) ? c.polarity() : "NEUTRAL";
        raw("<div class=\"concl p-" + pol + "\">");
        p("notice", alt);
        raw("<h4>");
        if (has(c.polarity())) el("span", "pol", ReportLabels.of(ReportLabels.POLARITY, c.polarity()));
        raw(e(c.title()));
        List<String> tags = new ArrayList<>();
        if (has(c.level())) tags.add(ReportLabels.of(ReportLabels.LEVEL, c.level()));
        if (r.topic() == Topic.CHILDREN && has(ReportLabels.school(c.school()))) tags.add(ReportLabels.school(c.school()));
        tags.addAll(list(c.tags()));
        if (!tags.isEmpty()) el("span", "tag", String.join(" · ", tags));
        raw("</h4>");
        el("div", "lbl", "规则结论");
        p(null, c.text());
        if (has(c.plainText())) {
            raw("<div class=\"plain\">");
            el("div", "lbl", "白话解读");
            p(null, c.plainText());
            raw("</div>");
        }
        // 典籍依据：只列古籍原文与出处，不附白话。
        if (!list(c.citations()).isEmpty()) {
            raw("<div class=\"cites\">");
            el("div", "lbl", "典籍依据");
            for (Citation ci : c.citations()) citation(ci);
            raw("</div>");
        }
        raw("</div>");
    }

    private void citation(Citation c) {
        String mask = SourceAnonymizer.INSTANCE.titleMask();
        boolean modern = (c.book() != null && c.book().contains(mask)) || (c.source() != null && c.source().contains(mask));
        String book = modern ? mask + "（原文不予展示）" : ReportLabels.book(c.book());
        String lines = c.lineStart() == null ? null : Objects.equals(c.lineStart(), c.lineEnd()) || c.lineEnd() == null
                ? "第 " + c.lineStart() + " 行" : "第 " + c.lineStart() + "–" + c.lineEnd() + " 行";
        raw("<div class=\"cite\">");
        if (!modern) p(null, c.quote());
        p("src", "出处：" + join(" · ", book, c.volume(), c.chapter(), lines));
        if (has(c.note())) p("src", "注：" + c.note());
        raw("</div>");
    }

    private void tiaoHou(TiaoHou t) {
        el("h3", "sec", "调候盘面");
        p("muted", "以日干与月令直接取调候用神，独立于子平格局与扶抑，二者互补，不互相覆盖。");
        facts(List.of(f("日干", t.dayStem()), f("月令", join(" · ", t.monthBranch(), t.monthName(), ReportLabels.of(ReportLabels.HALF, t.monthHalf()))),
                f("月令气候", t.climate()), f("调候评分", t.score() + "（" + ReportLabels.grade(t.grade()) + "）")));
        raw("<table class=\"grid\"><colgroup><col style=\"width:20%\"/><col style=\"width:80%\"/></colgroup>");
        for (String role : List.of("PRIMARY", "SECONDARY", "TABOO")) {
            String v = list(t.stems()).stream().filter(s -> role.equals(s.role())).sorted(Comparator.comparingInt(TiaoHou.StemStatus::order))
                    .map(s -> s.stem() + "（" + join(" · ", ReportLabels.of(ReportLabels.STATUS, s.status()), s.rooted() ? "通根" : null,
                            list(s.positions()).stream().map(x -> ReportLabels.of(ReportLabels.POSITION, x)).collect(Collectors.joining("、"))) + "）")
                    .collect(Collectors.joining("；"));
            raw("<tr>");
            el("td", "k", ReportLabels.ROLE.get(role));
            el("td", "l", v.isEmpty() ? "本组未列天干" : v);
            raw("</tr>");
        }
        raw("</table>");
        if (!list(t.decades()).isEmpty() || t.year() != null) {
            el("h3", "sec", "岁运调候配合");
            raw("<table class=\"grid\"><colgroup><col style=\"width:24%\"/><col style=\"width:10%\"/><col style=\"width:20%\"/><col style=\"width:8%\"/><col style=\"width:38%\"/></colgroup><tr>");
            for (String s : new String[]{"岁运", "干支", "配合", "评分", "效应"}) el("th", null, s);
            raw("</tr>");
            for (TiaoHou.Decade d : t.decades())
                thRow(join(" ", "第" + d.index() + "步", ReportLabels.range(d.startYear(), d.endYear(), "")), d.ganZhi(), d.grade(), d.score(), effects(d.effects(), "运", "—"));
            TiaoHou.Year y = t.year();
            if (y != null) thRow(y.year() + " 年", y.ganZhi(), y.grade(), y.score(), effects(y.effects(), "年", "此年未见明显的调候补足或破局效应。"));
            raw("</table>");
        }
    }

    private static String effects(List<TiaoHou.Effect> es, String scope, String none) {
        return list(es).isEmpty() ? none : es.stream().map(x -> ReportLabels.effect(x.type(), x.stem(), scope)).collect(Collectors.joining("；"));
    }

    private void thRow(String a, String gz, String grade, int score, String fx) {
        raw("<tr>");
        el("td", null, a); el("td", ReportLabels.element(gz), gz); el("td", null, ReportLabels.grade(grade)); el("td", null, score); el("td", "l", fx);
        raw("</tr>");
    }
}
