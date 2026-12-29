package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Topic;
import com.foresight.dto.Citation;
import com.foresight.dto.DeepReport;
import com.foresight.dto.Report;
import com.foresight.quota.ReadingGate;
import com.foresight.report.DeepReportAssembler;
import com.foresight.report.PdfRenderer;
import com.foresight.report.ReportGrantStore;
import com.foresight.report.ReportLimiter;
import com.foresight.security.Caller;
import com.foresight.security.SecurityRateLimiter;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DeepReportApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired ReadingGate gate;
    @Autowired SecurityRateLimiter security;
    @Autowired ReportLimiter limiter;
    @Autowired ReportGrantStore grants;
    @Autowired DeepReportAssembler assembler;
    @Autowired PdfRenderer renderer;

    static final String BASE = "/readings/deep-report";
    static final Map<String, Object> MALE = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1992-04-18", "birthTime", "10:20");
    static final Map<String, Object> FEMALE = Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "1995-09-07", "birthTime", "15:40");
    static final AtomicInteger SEQ = new AtomicInteger();
    static final String FOOTER = "免责声明：本报告仅供文化研究与研习参考，不构成任何决策建议。";

    record Who(long id, String jwt, String device, String ip, String phone) {}
    record Res(MockHttpServletResponse raw, JsonNode body) {
        JsonNode data() { return body.get("data"); }
        String h(String n) { return raw.getHeader(n); }
        byte[] bytes() { return raw.getContentAsByteArray(); }
    }

    @BeforeEach void on() { gate.setEnabled(true); security.resetAll(); }
    @AfterEach void off() throws Exception {
        gate.setEnabled(false);
        grants.setClock(null);
        limiter.configure(null);
        db.update("update site_configs set config_value='1' where config_key='report_pdf_cost'");
        awaitIdle();
    }

    void awaitIdle() throws InterruptedException {
        for (int i = 0; i < 600 && limiter.running() > 0; i++) Thread.sleep(50);
        assertEquals(0, limiter.running());
    }

    static Who guest() {
        int n = SEQ.incrementAndGet();
        return new Who(0, null, "pdf-" + UUID.randomUUID(), "10.77." + (n / 250) + "." + (n % 250 + 1), null);
    }

    Who user() throws Exception {
        Who g = guest();
        String phone = "177" + String.format("%08d", 5000 + SEQ.incrementAndGet());
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, Map.of("username", "pdf" + UUID.randomUUID().toString().substring(0, 8),
                "password", "secret123", "phone", phone, "deviceId", g.device(), "nickname", phone)).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), phone);
    }

    Res call(HttpMethod m, String path, Who w, Object body, String pass) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (pass != null) b.header("X-Reading-Pass", pass);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        boolean pdf = r.getContentType() != null && r.getContentType().startsWith("application/pdf");
        return new Res(r, pdf ? om.createObjectNode().put("code", 0) : om.readTree(r.getContentAsString(StandardCharsets.UTF_8)));
    }
    Res expect(Res r, int status, int code) {
        assertEquals(status, r.raw().getStatus(), r.body().toString());
        assertEquals(code, r.body().get("code").asInt(), r.body().toString());
        return r;
    }
    Res ok(HttpMethod m, String p, Who w, Object b) throws Exception { return expect(call(m, p, w, b, null), 200, 0); }
    Res pdf(Who w, Object b) throws Exception { return ok(HttpMethod.POST, BASE + "/pdf", w, b); }
    int left(Who w) throws Exception { return ok(HttpMethod.GET, "/quota", w, null).data().get("remaining").asInt(); }
    void balance(Who w, int n) { db.update("update user_quotas set remaining=? where user_id=?", n, w.id()); }

    static Map<String, Object> req(Object birth, Object... kv) {
        Map<String, Object> m = new HashMap<>(Map.of("birth", birth, "targetYear", 2027));
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    /** 每页文字，去掉空白以便匹配。 */
    static List<String> pages(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper s = new PDFTextStripper();
            List<String> out = new ArrayList<>();
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                s.setStartPage(i); s.setEndPage(i);
                out.add(s.getText(doc).replaceAll("\\s+", ""));
            }
            return out;
        }
    }
    static String text(byte[] pdf) throws Exception { return String.join("\n", pages(pdf)); }

    @Test
    void previewAssemblesAllChaptersFromEngineOutput() throws Exception {
        Who u = user();
        Res r = ok(HttpMethod.POST, BASE + "/preview", u, req(MALE, "name", "林知远", "includeSanming", true));
        JsonNode d = r.data();
        List<String> keys = new ArrayList<>();
        d.get("chapters").forEach(c -> keys.add(c.get("title").asText()));
        assertEquals(List.of("总览", "格局", "穷通调候", "十年大运与流年", "婚姻", "子女", "事业", "财运", "迁移与外出"), keys);
        assertEquals("ZHENQUAN_GUANSHA", d.at("/chapters/5/parts/0/report/childrenSchool").asText());
        assertEquals("DITIAN_SHISHANG", d.at("/chapters/5/parts/1/report/childrenSchool").asText());
        assertEquals("DECADE", d.at("/chapters/3/parts/0/report/topic").asText());
        assertEquals(2027, d.at("/chapters/3/parts/1/report/targetYear").asInt());
        for (JsonNode s : d.at("/chapters/0/parts/0/report/sections")) assertNotEquals("pattern", s.get("key").asText());
        for (JsonNode s : d.at("/chapters/1/parts/0/report/sections")) assertEquals("pattern", s.get("key").asText());

        // 与现有接口的输出逐字一致
        JsonNode same = expect(call(HttpMethod.POST, "/readings", u, Map.of("birth", MALE, "topic", "MARRIAGE", "save", false, "includeSanming", true),
                r.h("X-Reading-Pass")), 200, 0).data().get("report");
        assertEquals(same, d.at("/chapters/4/parts/0/report"));

        var scan = new SitewideAnonymizeTest.Scan(false);
        scan.scan(d);
        scan.done("quote", "plainText", "book");
    }

    @Test
    void previewFollowsReadingPass() throws Exception {
        Who u = user();
        Res first = ok(HttpMethod.POST, "/readings", u, Map.of("birth", MALE, "topic", "OVERALL"));
        assertEquals(98, left(u));
        Res free = expect(call(HttpMethod.POST, BASE + "/preview", u, req(MALE), first.h("X-Reading-Pass")), 200, 0);
        assertNull(free.h("X-Quota-Remaining"));
        assertEquals(98, left(u));
        assertEquals("97", expect(call(HttpMethod.POST, BASE + "/preview", u, req(FEMALE), first.h("X-Reading-Pass")), 200, 0).h("X-Quota-Remaining"));
        balance(u, 0);
        expect(call(HttpMethod.POST, BASE + "/preview", u, req(MALE), first.h("X-Reading-Pass")), 200, 0);
        expect(call(HttpMethod.POST, BASE + "/preview", u, req(MALE), null), 403, 40304);
    }

    @Test
    void chargesOnceAndRepeatsAreFreeFor24Hours() throws Exception {
        Who u = user();
        Instant t0 = Instant.parse("2027-03-01T02:00:00Z");
        grants.setClock(Clock.fixed(t0, ZoneOffset.UTC));
        var body = req(MALE, "name", "林知远");
        String pass = ok(HttpMethod.POST, "/readings", u, Map.of("birth", MALE, "topic", "OVERALL")).h("X-Reading-Pass");

        JsonNode q = ok(HttpMethod.POST, BASE + "/quote", u, body).data();
        assertEquals(1, q.get("cost").asInt());
        assertTrue(q.get("freeUntil").isNull());
        assertEquals(98, left(u));

        // 续看凭证不免 PDF 费用
        Res a = expect(call(HttpMethod.POST, BASE + "/pdf", u, body, pass), 200, 0);
        assertEquals("1", a.h("X-Report-Charged"));
        assertEquals("97", a.h("X-Quota-Remaining"));
        assertEquals(pass, a.h("X-Reading-Pass"));
        assertEquals("2027-03-02T10:00:00+08:00", a.h("X-Report-Free-Until"));
        assertTrue(a.h("Content-Disposition").matches("attachment; filename=\"zhiwei-bazi-report-\\d{8}\\.pdf\""));
        assertEquals(a.h("X-Report-Free-Until"), ok(HttpMethod.POST, BASE + "/quote", u, body).data().get("freeUntil").asText());
        assertTrue(ok(HttpMethod.GET, "/quota/ledger", u, null).data().at("/list/0/ref").asText().startsWith("report_pdf:"));

        grants.setClock(Clock.fixed(t0.plus(Duration.ofMinutes(24 * 60 - 1)), ZoneOffset.UTC));
        balance(u, 0);
        Res again = pdf(u, body);
        assertEquals("0", again.h("X-Report-Charged"));
        assertNull(again.h("X-Quota-Remaining"));
        assertEquals(a.h("X-Report-Free-Until"), again.h("X-Report-Free-Until"));

        // 不同选项、不同命盘、不同用户都是另一份报告
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(MALE, "name", "林知远", "hideName", true), null), 403, 40304);
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(FEMALE, "name", "林知远"), null), 403, 40304);
        Who other = user();
        assertTrue(ok(HttpMethod.POST, BASE + "/quote", other, body).data().get("freeUntil").isNull());

        grants.setClock(Clock.fixed(t0.plus(Duration.ofHours(24)), ZoneOffset.UTC));
        expect(call(HttpMethod.POST, BASE + "/pdf", u, body, null), 403, 40304);
        balance(u, 5);
        Res later = pdf(u, body);
        assertEquals("1", later.h("X-Report-Charged"));
        assertNotNull(later.h("X-Reading-Pass"));
        assertEquals(4, left(u));
    }

    @Test
    void adminConfigurableCost() throws Exception {
        Who g = guest();
        JsonNode d = ok(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!")).data();
        Who a = new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), null);
        assertEquals(1, ok(HttpMethod.GET, "/admin/quota-config", a, null).data().get("reportPdfCost").asInt());
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("reportPdfCost", -1), null), 400, 40001);
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("reportPdfCost", 1001), null), 400, 40001);
        ok(HttpMethod.PUT, "/admin/quota-config", a, Map.of("reportPdfCost", 3));
        assertEquals("3", db.queryForObject("select config_value from site_configs where config_key='report_pdf_cost'", String.class));

        Who u = user();
        balance(u, 2);
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(FEMALE), null), 403, 40304);
        assertEquals(2, left(u));
        balance(u, 10);
        assertEquals("7", pdf(u, req(FEMALE)).h("X-Quota-Remaining"));
        assertEquals(-3, db.queryForObject("select delta from quota_ledger where user_id=? and ref like 'report_pdf:%'", Integer.class, u.id()));

        ok(HttpMethod.PUT, "/admin/quota-config", a, Map.of("reportPdfCost", 0));
        balance(u, 0);
        Res free = pdf(u, req(MALE));
        assertEquals("0", free.h("X-Report-Charged"));
        assertNull(free.h("X-Reading-Pass"));
    }

    @Test
    void guestQuota() throws Exception {
        db.update("update site_configs set config_value='2' where config_key='report_pdf_cost'");
        Who g = guest();
        assertEquals("1", pdf(g, req(MALE)).h("X-Quota-Remaining"));
        expect(call(HttpMethod.POST, BASE + "/pdf", g, req(FEMALE), null), 403, 40305);
        assertEquals(1, left(g));
        assertEquals("0", pdf(g, req(MALE)).h("X-Report-Charged"));
    }

    @Test
    void layoutFooterTocAndBirthOnlyOnChartPage() throws Exception {
        gate.setEnabled(false);
        byte[] bytes = pdf(guest(), req(MALE, "name", "林知远")).bytes();
        String dump = System.getProperty("report.dump");
        if (dump != null) Files.write(Path.of(dump), bytes);
        assertTrue(bytes.length < 2_000_000, "PDF 过大: " + bytes.length);
        List<String> ps = pages(bytes);
        int n = ps.size();
        assertTrue(n >= 12);
        for (int i = 0; i < n; i++) {
            assertTrue(ps.get(i).contains(FOOTER), "第" + (i + 1) + "页缺免责声明");
            assertTrue(ps.get(i).contains("第" + (i + 1) + "页/共" + n + "页"), "第" + (i + 1) + "页页码错误");
        }
        assertTrue(ps.get(0).contains("林知远"));
        String[] nums = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};
        String[] titles = {"命盘", "总览", "格局", "穷通调候", "十年大运与流年", "婚姻", "子女", "事业", "财运", "迁移与外出"};
        for (int i = 0; i < titles.length; i++) {
            Matcher m = Pattern.compile(nums[i] + titles[i] + "(\\d+)").matcher(ps.get(1));
            assertTrue(m.find(), "目录缺少 " + titles[i] + ": " + ps.get(1));
            int page = Integer.parseInt(m.group(1));
            assertTrue(ps.get(page - 1).contains(nums[i] + "、" + titles[i]), titles[i] + " 目录页码错误");
        }
        for (int i = 0; i < n; i++) assertEquals(i == 2, ps.get(i).contains("1992-04-18"), "出生信息位置错误，第" + (i + 1) + "页");
        String all = String.join("", ps);
        for (String s : List.of("规则结论", "白话解读", "典籍依据", "出处：", "官煞派", "食伤派")) assertTrue(all.contains(s), s);
        var scan = new SitewideAnonymizeTest.Scan(false);
        scan.check("pdf", all);
        scan.done();
    }

    @Test
    void phoneNeverAppearsAndNameCanBeHidden() throws Exception {
        gate.setEnabled(false);
        Who u = user();
        assertFalse(text(pdf(u, req(FEMALE)).bytes()).contains(u.phone()));

        long id = ok(HttpMethod.POST, "/profiles", u, Map.of("name", "沈清禾" + u.phone(), "relation", "SELF", "birth", FEMALE)).data().get("id").asLong();
        Map<String, Object> body = new HashMap<>(Map.of("profileId", id, "targetYear", 2027));
        String shown = text(pdf(u, body).bytes());
        assertTrue(shown.contains("沈清禾"));
        assertFalse(shown.contains(u.phone()));

        body.put("hideName", true);
        byte[] hidden = pdf(u, body).bytes();
        assertFalse(text(hidden).contains("沈清禾"));
        try (PDDocument doc = Loader.loadPDF(hidden)) {
            assertFalse(String.valueOf(doc.getDocumentInformation().getTitle()).contains("沈清禾"));
        }
        JsonNode pre = ok(HttpMethod.POST, BASE + "/preview", u, body).data();
        assertTrue(pre.get("profileName").isNull());
        assertTrue(pre.get("nameHidden").asBoolean());
        expect(call(HttpMethod.POST, BASE + "/pdf", user(), body, null), 403, 40301);

        var opts = Map.of("trueSolarTime", true, "birthplace", Map.of("name", "某地" + u.phone(), "longitude", 110.0));
        String t = text(pdf(u, req(FEMALE, "name", "138-0013-8000<b>", "options", opts)).bytes());
        assertFalse(t.contains(u.phone()));
        assertFalse(t.contains("0013-8000"));
        assertTrue(t.contains("<b>"));
    }

    @Test
    void modernQuotesAreHiddenInPdf() throws Exception {
        DeepReport base = assembler.assemble(assembler.plan(Caller.ANONYMOUS, om.convertValue(req(MALE), DeepReport.Request.class)));
        var c = new Report.Conclusion("X-1", "测试结论", "测试正文", "NEUTRAL", null, List.of(), "ANY",
                List.of(new Citation("64卦卦名信息含义", "第一章", 1, 1, "不应外泄的现代原文", null),
                        new Citation("子平真诠评注", "论用神", 2, 2, "古籍原文示例", null)), "测试白话");
        var r = new Report(Topic.OVERALL, "总览", null, ChildrenSchool.ZHENQUAN_GUANSHA, "1", new Report.Summary(null, "摘要"),
                List.of(new Report.Section("x", "分节", List.of(c))), List.of(), null);
        String t = text(renderer.render(new DeepReport(base.title(), null, false, 2027, 1, false, "1", base.chart(),
                List.of(new DeepReport.Chapter("x", "测试", List.of(new DeepReport.Part("测试", r)))), base.disclaimer()), LocalDate.of(2027, 1, 1)));
        assertFalse(t.contains("不应外泄"));
        assertFalse(t.contains("卦名信息含义"));
        assertFalse(t.contains("子平真诠评注"));
        assertTrue(t.contains("出处：不知名著作（原文不予展示）"));
        assertTrue(t.contains("古籍原文示例"));
    }

    @Test
    void chartsWithoutDateOrHour() throws Exception {
        gate.setEnabled(false);
        var pillars = Map.of("calendarType", "PILLARS", "gender", "FEMALE", "pillars", Map.of("year", "庚午", "month", "辛巳", "day", "甲子", "hour", "丙寅"));
        assertTrue(text(pdf(guest(), req(pillars)).bytes()).contains("十、迁移与外出"));
        var noHour = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1988-01-02", "hourUnknown", true);
        assertTrue(text(pdf(guest(), req(noHour, "includeSanming", true)).bytes()).contains("十、迁移与外出"));
    }

    @Test
    void invalidInputLimitsAndTimeoutDoNotCharge() throws Exception {
        Who u = user();
        expect(call(HttpMethod.POST, BASE + "/pdf", u, Map.of(), null), 400, 40001);
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(MALE, "targetYear", 1800), null), 400, 40001);
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(MALE, "decadeIndex", 99), null), 400, 40001);

        limiter.configure(new ReportLimiter.Limits(1, 2, 10, 10, 10, 10, Duration.ofNanos(1)));
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(MALE), null), 504, 50401);
        awaitIdle();
        limiter.configure(new ReportLimiter.Limits(1, 2, 0, 10, 10, 0, Duration.ofSeconds(30)));
        expect(call(HttpMethod.POST, BASE + "/pdf", u, req(MALE), null), 429, 42901);
        expect(call(HttpMethod.POST, BASE + "/quote", u, req(MALE), null), 429, 42901);
        assertEquals(99, left(u));
    }
}
