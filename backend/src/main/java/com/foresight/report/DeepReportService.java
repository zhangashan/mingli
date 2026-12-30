package com.foresight.report;

import com.foresight.admin.ReadingEvents;
import com.foresight.domain.Times;
import com.foresight.dto.DeepReport;
import com.foresight.quota.ReadingGate;
import com.foresight.security.Caller;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

@Service
public class DeepReportService {
    private final BaziModuleHook modules;
    private final DeepReportAssembler assembler;
    private final PdfRenderer renderer;
    private final ReportLimiter limiter;
    private final ReportGrantStore grants;
    private final ReadingGate gate;
    private final ReadingEvents events;

    public DeepReportService(BaziModuleHook modules, DeepReportAssembler assembler, PdfRenderer renderer,
                             ReportLimiter limiter, ReportGrantStore grants, ReadingGate gate, ReadingEvents events) {
        this.events = events;
        this.modules = modules; this.assembler = assembler; this.renderer = renderer;
        this.limiter = limiter; this.grants = grants; this.gate = gate;
    }

    private static String fingerprint(DeepReportAssembler.Plan p) {
        return ReadingGate.reportFingerprint(p.chart(), p.optionsKey());
    }

    public DeepReport preview(Caller c, DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(req.includeSanming());
        DeepReportAssembler.Plan p = assembler.plan(c, req);
        String owner = gate.ownerKey(c, hr), ip = gate.guestIpKey(c, hr);
        DeepReport out = gate.preview(c, hr, hs, p.chart(), free -> limiter.preview(free, owner, ip, () -> assembler.assemble(p, c)));
        // 实际扣次的预览与普通测算一样计入测算事件
        if (hs.getHeader(ReadingGate.REMAINING_HEADER) != null) events.record(c, java.util.List.of(BaziModuleHook.MODULE));
        return out;
    }

    public DeepReport.Quote quote(Caller c, DeepReport.Request req, HttpServletRequest hr) {
        modules.require(req.includeSanming());
        limiter.checkQuote(gate.ownerKey(c, hr));
        ReadingGate.ReportQuote q = gate.quote(c, hr, fingerprint(assembler.plan(c, req)), grants);
        return new DeepReport.Quote(q.enabled(), q.cost(), q.remaining(), Times.format(q.freeUntil()), grants.hours());
    }

    public byte[] pdf(Caller c, DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(req.includeSanming());
        DeepReportAssembler.Plan p = assembler.plan(c, req);
        String owner = gate.ownerKey(c, hr), ip = gate.guestIpKey(c, hr);
        byte[] out = gate.reportPdf(c, hr, hs, p.chart(), fingerprint(p), grants,
                free -> limiter.export(free, owner, ip, () -> renderer.render(assembler.assemble(p, c), Times.now().toLocalDate())));
        if (hs.getHeader(ReadingGate.REMAINING_HEADER) != null) events.record(c, java.util.List.of(BaziModuleHook.MODULE));
        return out;
    }
}
