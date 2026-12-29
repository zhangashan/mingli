package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 不同用户同时认领游客数据（显式认领与登录时自动认领）不应失败。真实 MySQL 见 ClaimConcurrencyMysqlTest。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClaimConcurrencyTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired SecurityRateLimiter limiter;
    static final AtomicInteger SEQ = new AtomicInteger();

    record Res(int status, JsonNode body) {}
    record User(long id, String name, String jwt) {}

    int rounds() { return 5; }

    Res call(String path, String jwt, String guest, Object body) throws Exception {
        int n = SEQ.incrementAndGet();
        var b = post("/api/v1" + path).header("X-Real-IP", "10.171." + (n / 250 % 250) + "." + (n % 250));
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        if (guest != null) b.header("X-Guest-Token", guest);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        var r = mvc.perform(b).andReturn().getResponse();
        return new Res(r.getStatus(), om.readTree(r.getContentAsString(StandardCharsets.UTF_8)));
    }
    JsonNode ok(String path, String jwt, String guest, Object body) throws Exception {
        Res r = call(path, jwt, guest, body);
        assertEquals(200, r.status(), r.body().toString());
        return r.body().get("data");
    }
    static Map<String, Object> reading(int year) {
        return Map.of("birth", Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30"),
                "topic", "YEAR", "targetYear", year);
    }
    User user() throws Exception {
        String name = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String phone = "165" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        JsonNode d = ok("/auth/register", null, null, Map.of("username", name, "password", "secret123", "phone", phone, "deviceId", "cc-" + UUID.randomUUID()));
        return new User(d.at("/user/id").asLong(), name, d.get("accessToken").asText());
    }

    @Test
    void simultaneousClaimsAllSucceed() throws Exception {
        limiter.resetAll();
        int n = 4;
        List<User> users = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            User u = user();
            users.add(u);
            if (i % 2 == 1) ok("/readings", u.jwt(), null, reading(2000));
        }
        ExecutorService ex = Executors.newFixedThreadPool(n);
        List<String> failures = new ArrayList<>();
        try {
            for (int round = 0; round < rounds(); round++) {
                limiter.resetAll();
                boolean viaLogin = round % 2 == 1;
                List<String> guests = new ArrayList<>();
                for (int i = 0; i < n; i++) guests.add(ok("/guest/session", null, null, null).get("guestToken").asText());
                for (int k = 0; k < 2; k++) for (String g : guests) ok("/readings", null, g, reading(2010 + k));
                CyclicBarrier go = new CyclicBarrier(n);
                List<Future<Res>> fs = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    User u = users.get(i); String g = guests.get(i);
                    fs.add(ex.submit(() -> {
                        go.await(10, TimeUnit.SECONDS);
                        return viaLogin ? call("/auth/login", null, g, Map.of("username", u.name(), "password", "secret123"))
                                : call("/guest/claim", u.jwt(), g, null);
                    }));
                }
                for (var f : fs) {
                    Res r = f.get(60, TimeUnit.SECONDS);
                    JsonNode c = viaLogin ? r.body().at("/data/claimed/claimedRecords") : r.body().at("/data/claimedRecords");
                    if (r.status() != 200 || c.asInt() != 2) failures.add("round " + round + ": " + r.status() + " " + r.body().path("message").asText());
                }
            }
        } finally { ex.shutdownNow(); limiter.resetAll(); }
        assertEquals(List.of(), failures);
        for (int i = 0; i < n; i++)
            assertEquals(rounds() * 2 + i % 2, db.queryForObject("select count(*) from fortune_records where user_id = ?", Integer.class, users.get(i).id()));
    }
}
