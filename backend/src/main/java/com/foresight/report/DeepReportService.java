package com.foresight.report;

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

    public DeepReportService(BaziModuleHook modules, DeepReportAssembler assembler, PdfRenderer renderer,
                             ReportLimiter limiter, ReportGrantStore grants, ReadingGate gate) {
        this.modules = modules; this.assembler = assembler; this.renderer = renderer;
        this.limiter = limiter; this.grants = grants; this.gate = gate;
    }

    private static String fingerprint(DeepReportAssembler.Plan p) {
        return ReadingGate.reportFingerprint(p.chart(), p.optionsKey());
    }

    public DeepReport preview(Caller c, DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        modules.require();
        DeepReportAssembler.Plan p = assembler.plan(c, req);
        String owner = gate.ownerKey(c, hr), ip = gate.guestIpKey(c, hr);
        return gate.preview(c, hr, hs, p.chart(), () -> limiter.run(owner, ip, () -> assembler.assemble(p)));
    }

    public DeepReport.Quote quote(Caller c, DeepReport.Request req, HttpServletRequest hr) {
        modules.require();
        limiter.checkQuote(gate.ownerKey(c, hr));
        ReadingGate.ReportQuote q = gate.quote(c, hr, fingerprint(assembler.plan(c, req)), grants);
        return new DeepReport.Quote(q.enabled(), q.cost(), q.remaining(), Times.format(q.freeUntil()), grants.hours());
    }

    public byte[] pdf(Caller c, DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        modules.require();
        DeepReportAssembler.Plan p = assembler.plan(c, req);
        String owner = gate.ownerKey(c, hr), ip = gate.guestIpKey(c, hr);
        return gate.reportPdf(c, hr, hs, p.chart(), fingerprint(p), grants,
                () -> limiter.run(owner, ip, () -> renderer.render(assembler.assemble(p), Times.now().toLocalDate())));
    }
}
