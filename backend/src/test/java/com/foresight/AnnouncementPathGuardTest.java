package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.io.ByteArrayOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** 公告公开接口的限流与维护模式，包含百分号编码、双斜杠、大小写、结尾斜杠等路径变体。请求经原始 Socket 发送。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.security.rate-limit.api-per-minute=10"})
class AnnouncementPathGuardTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired SecurityRateLimiter limiter;
    @Autowired SiteConfigService site;

    static final List<String> VARIANTS = List.of("/api/v1/announcements", "/api/v1/%61nnouncements", "/api/v1//announcements",
            "/api/v1/Announcements", "/api/v1/announcements/", "/api/v1/%61nnouncements/1", "/api/v1//announcements/1");

    @BeforeEach @AfterEach
    void reset() {
        limiter.resetAll();
        site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, true));
    }

    record Resp(int status, JsonNode body) {}

    Resp get(String path, String ip) throws Exception {
        String req = "GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nX-Forwarded-For: " + ip + "\r\n\r\n";
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII));
            s.getOutputStream().flush();
            byte[] all = s.getInputStream().readAllBytes();
            String text = new String(all, StandardCharsets.UTF_8);
            int split = text.indexOf("\r\n\r\n");
            String head = text.substring(0, split);
            String body = text.substring(split + 4);
            if (head.toLowerCase().contains("transfer-encoding: chunked")) body = dechunk(all, split + 4);
            int status = Integer.parseInt(head.split("\r\n")[0].split(" ")[1]);
            int j = body.indexOf('{');
            return new Resp(status, j < 0 ? om.createObjectNode() : om.readTree(body.substring(j)));
        }
    }

    static String dechunk(byte[] all, int start) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int i = start;
        while (i < all.length) {
            int e = i;
            while (e + 1 < all.length && !(all[e] == '\r' && all[e + 1] == '\n')) e++;
            int len = Integer.parseInt(new String(all, i, e - i, StandardCharsets.US_ASCII).trim().split(";")[0], 16);
            if (len == 0) break;
            o.write(all, e + 2, len);
            i = e + 2 + len + 2;
        }
        return o.toString(StandardCharsets.UTF_8);
    }

    @Test
    void announcementPathsAreRateLimitedIncludingVariants() throws Exception {
        int n = 0;
        for (String p : VARIANTS) {
            limiter.resetAll();
            String ip = "10.66.1." + (++n + 10);
            int limited = 0;
            for (int i = 0; i < 12; i++) if (get(p, ip).status() == 429) limited++;
            assertTrue(limited >= 2, p + " should be rate limited, limited=" + limited);
        }
    }

    @Test
    void announcementPathsBlockedDuringMaintenanceIncludingVariants() throws Exception {
        site.update(new SiteConfigService.SiteConfigUpdate(null, null, true, null, null));
        int n = 0;
        for (String p : VARIANTS) {
            Resp r = get(p, "10.66.2." + (++n + 10));
            assertEquals(503, r.status(), p + " -> " + r.body());
            assertEquals(50301, r.body().path("code").asInt());
        }
        assertEquals(200, get("/api/v1/site/public-config", "10.66.2.99").status());
    }
}
