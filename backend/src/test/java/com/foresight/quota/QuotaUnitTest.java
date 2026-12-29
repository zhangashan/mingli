package com.foresight.quota;

import com.foresight.config.ForesightProperties;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class QuotaUnitTest {
    @Test
    void inviteCodesAreRandomAndNormalized() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            String c = InviteCodes.generate();
            assertEquals(c, InviteCodes.normalize(" " + c.toLowerCase() + " "));
            assertTrue(seen.add(c));
        }
        assertNull(InviteCodes.normalize(null));
        assertNull(InviteCodes.normalize("0000000001"));
        assertNull(InviteCodes.normalize("ABC"));
    }

    @Test
    void deviceHeaderValidation() {
        assertNull(InviteCodes.device("short"));
        assertNull(InviteCodes.device("x".repeat(129)));
        assertNull(InviteCodes.device("has space 0123456789"));
        assertEquals("device-0123456789", InviteCodes.device("device-0123456789"));
    }

    @Test
    void ipv6BucketedByPrefix() {
        assertEquals(QuotaService.ipBucket("2001:db8:1:2::1"), QuotaService.ipBucket("2001:db8:1:2:ffff::9"));
        assertNotEquals(QuotaService.ipBucket("2001:db8:1:2::1"), QuotaService.ipBucket("2001:db8:1:3::1"));
        assertEquals("1.2.3.4", QuotaService.ipBucket("1.2.3.4"));
    }

    @Test
    void passIsBoundToOwnerChartAndExpiry() {
        var props = new ForesightProperties(new ForesightProperties.Jwt("unit-test-secret-0123456789abcdef", Duration.ofDays(1)), null, null, null);
        var p = new ReadingPass(props, null, Duration.ofHours(1));
        String t = p.issue("u:1", "fp");
        assertTrue(p.valid(t, "u:1", "fp"));
        assertFalse(p.valid(t, "u:2", "fp"));
        assertFalse(p.valid(t, "u:1", "other"));
        String sig = t.substring(t.indexOf('.'));
        assertFalse(p.valid((System.currentTimeMillis() / 1000 + 99999) + sig, "u:1", "fp"));
        assertFalse(p.valid("1000" + sig, "u:1", "fp"));
        assertFalse(p.valid(null, "u:1", "fp"));
    }

    @Test
    void migrationGrantsExistingUsersOnce() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:qmig;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").target("5").load().migrate();
        var db = new JdbcTemplate(ds);
        db.update("insert into users (id, username, password_hash, nickname, register_device_id) values (7, 'legacy', 'x', 'legacy', 'legacy-device-0001')");
        Flyway fw = Flyway.configure().dataSource(ds).locations("classpath:db/migration").load();
        fw.migrate();
        fw.migrate();
        assertEquals(99, db.queryForObject("select remaining from user_quotas where user_id=7", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=7 and delta=99", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from user_devices where user_id=7", Integer.class));
    }
}
