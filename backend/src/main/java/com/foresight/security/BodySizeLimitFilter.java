package com.foresight.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.ApiResponse;
import com.foresight.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * 拒绝含分号的请求路径，并限制用户侧接口（含全部测算接口）的请求体。后台接口除外，上传另有限制。
 * 不区分 Content-Type。声明了长度的请求由容器按该长度截断；未声明长度（分块传输）的先读入有限字节再放行。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class BodySizeLimitFilter extends OncePerRequestFilter {
    public static final int MAX_BYTES = 64 * 1024;
    private final ObjectMapper om;

    public BodySizeLimitFilter(ObjectMapper om) { this.om = om; }

    /** 路径中不接受分号（矩阵参数），包括编码与双重编码形式；查询串不受影响。 */
    static boolean hasSemicolon(String uri) {
        if (uri == null) return false;
        String u = uri.toLowerCase(java.util.Locale.ROOT);
        return u.indexOf(';') >= 0 || u.contains("%3b") || u.contains("%253b");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        if (hasSemicolon(req.getRequestURI())) return false;
        String m = req.getMethod();
        if ("GET".equals(m) || "HEAD".equals(m) || "OPTIONS".equals(m)) return true;
        return req.getRequestURI().startsWith("/api/v1/admin/") && !req.getRequestURI().contains("..");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (hasSemicolon(req.getRequestURI())) { reject(res, ErrorCode.VALIDATION, "请求路径无效"); return; }
        if (req.getContentLengthLong() > MAX_BYTES) { reject(res); return; }
        if (req.getContentLengthLong() >= 0 && req.getHeader("Transfer-Encoding") == null) { chain.doFilter(req, res); return; }
        byte[] body = req.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) { reject(res); return; }
        chain.doFilter(new Buffered(req, body), res);
    }

    private void reject(HttpServletResponse res) throws IOException { reject(res, ErrorCode.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE.message); }

    private void reject(HttpServletResponse res, ErrorCode e, String message) throws IOException {
        res.setStatus(e.http);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(om.writeValueAsString(ApiResponse.fail(e.code, message, null)));
    }

    private static final class Buffered extends HttpServletRequestWrapper {
        private final byte[] body;
        Buffered(HttpServletRequest req, byte[] body) { super(req); this.body = body; }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override public int read() { return in.read(); }
                @Override public int read(byte[] b, int off, int len) { return in.read(b, off, len); }
                @Override public boolean isFinished() { return in.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener l) { throw new UnsupportedOperationException(); }
            };
        }

        @Override
        public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8)); }
    }
}
