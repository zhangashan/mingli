package com.foresight.report;

import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ReportUnitTest {
    static ReportLimiter limiter(int user, int global, int perUser, int perIp, int all, long ms) {
        return new ReportLimiter(new ReportLimiter.Limits(user, global, perUser, perIp, all, 2, Duration.ofMillis(ms)));
    }
    static void fails(ErrorCode code, Runnable r) {
        assertEquals(code, assertThrows(ApiException.class, r::run).error());
    }
    static void await(CountDownLatch l) {
        boolean done = false;
        while (!done) { try { l.await(); done = true; } catch (InterruptedException e) { /* 模拟不响应中断的任务 */ } }
    }

    @Test
    void concurrencyLimits() throws Exception {
        ReportLimiter l = limiter(1, 2, 100, 100, 100, 10_000);
        ExecutorService ex = Executors.newFixedThreadPool(2);
        CountDownLatch in = new CountDownLatch(2), go = new CountDownLatch(1);
        try {
            Future<?> a = ex.submit(() -> l.run("a", null, () -> { in.countDown(); await(go); return 1; }));
            while (l.running() < 1) Thread.sleep(5);
            fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("a", null, () -> 1));
            Future<?> b = ex.submit(() -> l.run("b", null, () -> { in.countDown(); await(go); return 1; }));
            assertTrue(in.await(5, TimeUnit.SECONDS));
            fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("c", null, () -> 1));
            go.countDown();
            a.get(); b.get();
            while (l.running() > 0) Thread.sleep(5);
            assertEquals(7, l.run("a", null, () -> 7));
        } finally { go.countDown(); ex.shutdownNow(); l.shutdown(); }
    }

    @Test
    void freePreviewsCannotStarveExports() {
        ReportLimiter l = limiter(1, 2, 10, 30, 8, 5_000);
        for (int i = 0; i < 6; i++) l.preview(true, "u" + i, null, () -> 1);
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.preview(true, "x", null, () -> 1));
        l.preview(false, "y", null, () -> 1); l.preview(false, "z", null, () -> 1);
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.preview(false, "w", null, () -> 1));
        assertEquals(1, l.export(false, "u0", null, () -> 1));
        l.shutdown();
    }

    @Test
    void rateLimits() {
        ReportLimiter l = limiter(5, 5, 2, 3, 5, 5_000);
        l.run("a", "ip", () -> 1); l.run("a", "ip", () -> 1);
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("a", "ip", () -> 1));
        l.run("b", "ip", () -> 1);
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("c", "ip", () -> 1));
        l.run("d", null, () -> 1); l.run("e", null, () -> 1);
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("f", null, () -> 1));
        l.checkQuote("a"); l.checkQuote("a");
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.checkQuote("a"));
        l.shutdown();
    }

    @Test
    void timeoutKeepsSlotUntilWorkEnds() throws Exception {
        ReportLimiter l = limiter(1, 1, 100, 100, 100, 100);
        CountDownLatch go = new CountDownLatch(1);
        fails(ErrorCode.REPORT_TIMEOUT, () -> l.run("a", null, () -> { await(go); return 1; }));
        assertEquals(1, l.running());
        fails(ErrorCode.TOO_MANY_REQUESTS, () -> l.run("b", null, () -> 1));
        go.countDown();
        for (int i = 0; i < 500 && l.running() > 0; i++) Thread.sleep(10);
        assertEquals(0, l.running());
        fails(ErrorCode.NOT_FOUND, () -> l.run("a", null, () -> { throw new ApiException(ErrorCode.NOT_FOUND); }));
        l.shutdown();
    }

    @Test
    void scrubsPhones() {
        for (String s : List.of("13800138000", "+86 13800138000", "138-0013-8000", "138 0013 8000", "１３８００１３８０００", "张三13800138000"))
            assertTrue(ReportPrivacy.scrub(s).endsWith(ReportPrivacy.MASK), s);
        for (String s : List.of("1998-12-23 20:30", "2023–2032", "第 1958–1960 行", "2023 2033 2043"))
            assertEquals(s, ReportPrivacy.scrub(s));
        assertNull(ReportPrivacy.userText("  \u200b "));
        assertEquals("《子平真诠》（某知名大师评注）", ReportLabels.book("子平真诠（某知名大师评注）"));
        assertEquals("《三命通会》", ReportLabels.book("《三命通会》"));
    }

    @Test
    void fontCoversReportCharacters() throws Exception {
        PdfRenderer r = new PdfRenderer();
        Set<Integer> missing = new TreeSet<>();
        List<Path> files = new ArrayList<>();
        Path rules = Path.of("src/main/resources/rules");
        for (Path root : List.of(rules, Path.of("src/main/java/com/foresight/report"), Path.of("src/main/resources/report"),
                Path.of("src/main/resources/db/migration/V2__seed_birthplaces.sql"))) {
            try (Stream<Path> s = Files.walk(root)) {
                s.filter(Files::isRegularFile).filter(p -> {
                    String x = p.toString().replace('\\', '/');
                    return !x.matches(".*/content/(liuyao|meihua|xiaoliuren|cezi|hepan|categories)\\.json")
                            && !x.contains("/liuyao/") && !x.contains("/meihua/") && !x.contains("/xiaoliuren/") && !x.contains("/sources/");
                }).forEach(files::add);
            }
        }
        for (Path p : files) Files.readString(p).codePoints()
                .filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN && !r.hasGlyph(c)).forEach(missing::add);
        assertTrue(missing.isEmpty(), "字体缺字，请用 tools/build_report_font.py 重新生成: "
                + missing.stream().map(Character::toString).reduce("", String::concat));
        assertTrue(Files.size(Path.of("src/main/resources" + PdfRenderer.FONT)) < 5_000_000);
    }
}
