package com.foresight;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForwardedProtoTest {
    @Autowired MockMvc mvc;
    @Autowired Environment env;

    int status(String remote, String proto, String origin) throws Exception {
        MockHttpServletRequestBuilder b = post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Origin", origin).with(r -> { r.setRemoteAddr(remote); r.setServerName("admin.example.test"); r.setServerPort(80); return r; });
        if (proto != null) b.header("X-Forwarded-Proto", proto);
        return mvc.perform(b).andReturn().getResponse().getStatus();
    }

    @Test
    void trustedProxyProtoMakesSameOrigin() throws Exception {
        String same = "https://admin.example.test";
        assertEquals(403, status("127.0.0.1", null, same));
        assertEquals(400, status("127.0.0.1", "https", same));
        assertEquals(403, status("203.0.113.9", "https", same), "非可信来源的转发头不采信");
        assertEquals(403, status("127.0.0.1", "https,http", same));
        assertEquals(403, status("127.0.0.1", "https", "https://evil.example.test"), "其他来源仍按 CORS 拒绝");
    }

    @Test
    void giftRedeemLimitsAreMapped() throws Exception {
        String yml = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/application.yml"));
        assertTrue(yml.contains("gift-redeem-user-per-minute: ${RATE_LIMIT_GIFT_REDEEM_USER_PER_MIN:5}"));
        assertTrue(yml.contains("gift-redeem-ip-per-minute: ${RATE_LIMIT_GIFT_REDEEM_IP_PER_MIN:10}"));
        assertEquals("5", env.getProperty("app.security.rate-limit.gift-redeem-user-per-minute"));
    }
}
