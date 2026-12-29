package com.foresight.report;

import com.foresight.dto.DeepReport;
import com.foresight.output.OutputRewriter;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.util.XRLog;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.BitSet;
import java.util.Objects;
import java.util.logging.Level;

/** 用 OpenHTMLToPDF 渲染报告。字体随包分发，嵌入 PDF 时再按实际用字子集化。 */
@Component
public class PdfRenderer {
    public static final String FONT = "/fonts/ZhiweiSerifSC-Regular.ttf";

    private final byte[] font;
    private final BitSet glyphs = new BitSet();

    public PdfRenderer() {
        for (String name : XRLog.listRegisteredLoggers()) XRLog.setLevel(name, Level.WARNING);
        try (InputStream in = Objects.requireNonNull(PdfRenderer.class.getResourceAsStream(FONT), FONT)) {
            font = in.readAllBytes();
            try (TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBuffer(font))) {
                CmapLookup cmap = ttf.getUnicodeCmapLookup();
                for (int c = 0x20; c <= 0x3FFFF; c++) if (cmap.getGlyphId(c) > 0) glyphs.set(c);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public boolean hasGlyph(int codePoint) { return codePoint >= 0 && glyphs.get(codePoint); }

    public byte[] render(DeepReport report, LocalDate date) {
        // PDF 不经过 HTTP 输出层，这里再确保一次匿名化与现代引文隐藏。
        String html = DeepReportHtml.build(OutputRewriter.INSTANCE.typed(report), date, this::hasGlyph);
        ReportLimiter.checkCancelled();
        ByteArrayOutputStream out = new ByteArrayOutputStream(512 * 1024);
        PdfRendererBuilder b = new PdfRendererBuilder();
        b.useFastMode();
        b.useFont(() -> new ByteArrayInputStream(font), "ReportSerif", 400, BaseRendererBuilder.FontStyle.NORMAL, true);
        // 模板不引用任何外部资源，禁止加载网络或本地文件。
        b.useUriResolver((base, uri) -> uri != null && uri.startsWith("#") ? uri : null);
        b.withHtmlContent(html, null);
        b.toStream(out);
        try { b.run(); } catch (IOException e) { throw new UncheckedIOException(e); }
        return out.toByteArray();
    }
}
