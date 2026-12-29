package com.foresight.report;

import com.foresight.domain.Times;
import com.foresight.quota.ReadingGate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** 同一报告的免重复扣次期，从首次扣次起算，重复下载不顺延。 */
@Component
public class ReportGrantStore implements ReadingGate.ReportGrants {
    private final JdbcTemplate db;
    private final Duration window;
    private volatile Clock clock = Clock.system(Times.BEIJING);

    public ReportGrantStore(JdbcTemplate db, @Value("${app.report-pdf.free-window:24h}") Duration window) {
        this.db = db; this.window = window;
    }

    public void setClock(Clock c) { clock = c == null ? Clock.system(Times.BEIJING) : c.withZone(Times.BEIJING); }

    public int hours() { return (int) window.toHours(); }

    private LocalDateTime now() { return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS); }

    @Override
    public LocalDateTime activeUntil(String owner, String fp) {
        List<LocalDateTime> r = db.query("select expires_at from report_pdf_grants where owner_hash = ? and fingerprint = ? and expires_at > ?",
                (rs, i) -> rs.getObject(1, LocalDateTime.class), owner, fp, now());
        return r.isEmpty() ? null : r.get(0);
    }

    @Override
    public LocalDateTime grant(String owner, String fp, int cost) {
        LocalDateTime now = now(), until = now.plus(window);
        db.update("delete from report_pdf_grants where owner_hash = ? and fingerprint = ?", owner, fp);
        db.update("insert into report_pdf_grants (owner_hash, fingerprint, cost, created_at, expires_at) values (?,?,?,?,?)",
                owner, fp, cost, now, until);
        return until;
    }

    @Scheduled(cron = "0 45 3 * * ?", zone = "Asia/Shanghai")
    public void cleanup() { db.update("delete from report_pdf_grants where expires_at <= ?", now()); }
}
