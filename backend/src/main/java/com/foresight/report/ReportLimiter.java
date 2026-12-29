package com.foresight.report;

import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * 深度报告的限流与超时保护。任务在固定大小的线程池中执行，不排队：
 * 每用户并发、全局并发、每用户 / 游客 IP / 全局每分钟频率任一超限即返回 429。
 * 预览与导出各自独立计算频率和全局并发；免扣的重复请求在全站额度中只能用到四分之三，其余留给付费请求。
 * 超时后立即向调用方返回错误，但名额要等任务真正结束才释放，避免失控任务堆积。
 */
@Component
public class ReportLimiter {
    public record Limits(int userConcurrency, int globalConcurrency, int userPerMinute, int guestIpPerMinute,
                         int globalPerMinute, int quotePerMinute, Duration timeout) {}

    private static final long WINDOW = 60_000;
    private static final int MAX_KEYS = 50_000;
    private static final ThreadLocal<Long> DEADLINE = new ThreadLocal<>();

    private final Limits defaults;
    private volatile Limits limits;
    private final ExecutorService pool;
    private final Map<String, Integer> running = new HashMap<>();
    private final Map<String, Deque<Long>> hits = new HashMap<>();
    private int total;
    private final Map<String, Integer> laneTotal = new HashMap<>();

    @Autowired
    public ReportLimiter(@Value("${app.report-pdf.user-concurrency:1}") int userConcurrency,
                         @Value("${app.report-pdf.global-concurrency:2}") int globalConcurrency,
                         @Value("${app.report-pdf.user-per-minute:10}") int userPerMinute,
                         @Value("${app.report-pdf.guest-ip-per-minute:30}") int guestIpPerMinute,
                         @Value("${app.report-pdf.global-per-minute:120}") int globalPerMinute,
                         @Value("${app.report-pdf.quote-per-minute:30}") int quotePerMinute,
                         @Value("${app.report-pdf.timeout:30s}") Duration timeout) {
        this(new Limits(userConcurrency, globalConcurrency, userPerMinute, guestIpPerMinute, globalPerMinute, quotePerMinute, timeout));
    }

    public ReportLimiter(Limits l) {
        this.defaults = l;
        this.limits = l;
        AtomicInteger n = new AtomicInteger();
        // 并发由 admit() 控制，这里只负责提供线程。
        this.pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "report-pdf-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    /** 供测试调整限额；传 null 恢复配置值。 */
    public synchronized void configure(Limits l) {
        limits = l == null ? defaults : l;
        hits.clear();
    }

    public Limits limits() { return limits; }

    public synchronized int running() { return total; }

    /** 任务内的协作式取消检查。 */
    static void checkCancelled() {
        Long d = DEADLINE.get();
        if (Thread.currentThread().isInterrupted() || (d != null && System.nanoTime() - d > 0))
            throw new ApiException(ErrorCode.REPORT_TIMEOUT);
    }

    public synchronized void checkQuote(String owner) {
        long now = System.currentTimeMillis();
        if (!fits("q:" + owner, limits.quotePerMinute(), now)) throw busy("请求过于频繁，请稍后再试");
        record("q:" + owner, now);
    }

    public <T> T run(String owner, String guestIp, Supplier<T> work) { return run("", false, owner, guestIp, work); }

    public <T> T preview(boolean free, String owner, String guestIp, Supplier<T> work) { return run("preview/", free, owner, guestIp, work); }

    public <T> T export(boolean free, String owner, String guestIp, Supplier<T> work) { return run("export/", free, owner, guestIp, work); }

    private <T> T run(String lane, boolean free, String owner, String guestIp, Supplier<T> work) {
        Limits l = limits;
        admit(lane, free, owner, guestIp, l);
        long nanos = l.timeout().toNanos();
        long deadline = System.nanoTime() + nanos;
        FutureTask<T> task = new FutureTask<>(() -> {
            DEADLINE.set(deadline);
            try { return work.get(); } finally { DEADLINE.remove(); }
        });
        try {
            pool.execute(() -> { try { task.run(); } finally { release(lane, owner); } });
        } catch (RejectedExecutionException e) {
            release(lane, owner);
            throw busy("报告服务繁忙，请稍后再试");
        }
        try {
            return task.get(nanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            task.cancel(true);
            throw new ApiException(ErrorCode.REPORT_TIMEOUT);
        } catch (InterruptedException e) {
            task.cancel(true);
            Thread.currentThread().interrupt();
            throw new ApiException(ErrorCode.REPORT_TIMEOUT);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException("报告生成失败", e.getCause());
        }
    }

    private synchronized void admit(String lane, boolean free, String owner, String guestIp, Limits l) {
        long now = System.currentTimeMillis();
        int mine = running.getOrDefault(owner, 0);
        if (mine >= l.userConcurrency()) throw busy("已有报告正在生成，请等待完成后再试");
        int inLane = laneTotal.getOrDefault(lane, 0);
        if (inLane >= l.globalConcurrency()) throw busy("当前生成报告的人数较多，请稍后再试");
        if (!fits(lane + "u:" + owner, l.userPerMinute(), now)) throw busy("报告请求过于频繁，请一分钟后再试");
        if (guestIp != null && !fits(lane + "i:" + guestIp, l.guestIpPerMinute(), now)) throw busy("报告请求过于频繁，请一分钟后再试");
        if (!fits(lane + "all", l.globalPerMinute(), now)) throw busy("当前生成报告的人数较多，请稍后再试");
        if (free && !fits(lane + "free", Math.max(1, l.globalPerMinute() * 3 / 4), now)) throw busy("当前生成报告的人数较多，请稍后再试");
        record(lane + "u:" + owner, now);
        if (guestIp != null) record(lane + "i:" + guestIp, now);
        record(lane + "all", now);
        if (free) record(lane + "free", now);
        running.put(owner, mine + 1);
        laneTotal.put(lane, inLane + 1);
        total++;
    }

    private synchronized void release(String lane, String owner) {
        running.computeIfPresent(owner, (k, v) -> v <= 1 ? null : v - 1);
        laneTotal.computeIfPresent(lane, (k, v) -> v - 1);
        total--;
    }

    private boolean fits(String key, int max, long now) {
        Deque<Long> q = hits.get(key);
        if (q == null) return max > 0;
        while (!q.isEmpty() && now - q.peekFirst() >= WINDOW) q.pollFirst();
        return q.size() < max;
    }

    private void record(String key, long now) {
        if (hits.size() >= MAX_KEYS) {
            hits.values().removeIf(q -> q.isEmpty() || now - q.peekLast() >= WINDOW);
            if (hits.size() >= MAX_KEYS) throw busy("报告服务繁忙，请稍后再试");
        }
        hits.computeIfAbsent(key, k -> new ArrayDeque<>()).addLast(now);
    }

    private static ApiException busy(String msg) { return new ApiException(ErrorCode.TOO_MANY_REQUESTS, msg); }

    @PreDestroy
    public void shutdown() { pool.shutdownNow(); }
}
