package com.foresight;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.foresight.config.AdminInitializer;
import com.foresight.config.ForesightProperties;
import com.foresight.config.MissingJwtSecretFailureAnalyzer;
import com.foresight.entity.User;
import com.foresight.repository.UserRepository;
import com.foresight.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 生产配置、JWT_SECRET 启动失败提示与初始管理员初始化三种情形的回归测试。 */
class ProdConfigAndAdminInitTest {

    private static final String VALID_INIT_PASSWORD = "InitAdmin2026x";

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private Logger adminLogger;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void attachLogCapture() {
        adminLogger = (Logger) LoggerFactory.getLogger(AdminInitializer.class);
        logs = new ListAppender<>();
        logs.start();
        adminLogger.addAppender(logs);
    }

    @AfterEach
    void detachLogCapture() {
        adminLogger.detachAppender(logs);
    }

    private String allLogs() {
        StringBuilder sb = new StringBuilder();
        for (ILoggingEvent e : logs.list) sb.append(e.getLevel()).append(' ').append(e.getFormattedMessage()).append('\n');
        return sb.toString();
    }

    private boolean hasLog(Level level, String fragment) {
        return logs.list.stream().anyMatch(e -> e.getLevel() == level && e.getFormattedMessage().contains(fragment));
    }

    // ---------- AdminInitializer ----------

    @Test
    void caseA_noAdminWithValidPasswordCreatesAdminAndLogsInfoWithoutPlaintext() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(false);
        when(repo.existsByUsername("opsadmin")).thenReturn(false);

        new AdminInitializer(repo, encoder, "opsadmin", VALID_INIT_PASSWORD).run(new DefaultApplicationArguments());

        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(repo, times(1)).save(captor.capture());
        User saved = captor.getValue();
        assertEquals("opsadmin", saved.getUsername());
        assertEquals("ADMIN", saved.getRole());
        assertEquals("ACTIVE", saved.getStatus());
        assertTrue(encoder.matches(VALID_INIT_PASSWORD, saved.getPasswordHash()));

        assertTrue(hasLog(Level.INFO, "初始化成功"), allLogs());
        assertTrue(hasLog(Level.INFO, "ADMIN_INIT_PASSWORD"), allLogs());
        assertTrue(hasLog(Level.INFO, "修改管理员密码"), allLogs());
        assertFalse(allLogs().contains(VALID_INIT_PASSWORD), "日志不得包含初始密码明文");
    }

    @Test
    void caseA_defaultUsernameUsedWhenInitUsernameBlank() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(false);
        new AdminInitializer(repo, encoder, "", VALID_INIT_PASSWORD).run(new DefaultApplicationArguments());
        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(repo).save(captor.capture());
        assertEquals("admin", captor.getValue().getUsername());
    }

    @Test
    void caseA_weakPasswordIsRejectedWithWarnAndNoAdminCreated() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(false);
        for (String weak : List.of("12345678", "onlyletters", "a1b2c3")) {
            new AdminInitializer(repo, encoder, "admin", weak).run(new DefaultApplicationArguments());
            assertFalse(allLogs().contains(weak), "日志不得包含密码明文");
        }
        verify(repo, never()).save(any());
        assertTrue(hasLog(Level.WARN, "不符合强密码策略"), allLogs());
    }

    @Test
    void caseB_noAdminAndBlankPasswordLogsWarnAndCreatesNothing() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(false);
        for (String blank : new String[]{null, "", "   "}) {
            new AdminInitializer(repo, encoder, "admin", blank).run(new DefaultApplicationArguments());
        }
        verify(repo, never()).save(any());
        assertTrue(hasLog(Level.WARN, "尚无管理员"), allLogs());
        assertTrue(hasLog(Level.WARN, "ADMIN_INIT_PASSWORD"), allLogs());
        assertTrue(hasLog(Level.WARN, "ADMIN_INIT_USERNAME"), allLogs());
    }

    @Test
    void caseC_existingAdminWithLingeringPasswordIsNotOverwrittenAndLogsWarn() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(true);
        User existing = new User();
        existing.setUsername("admin");
        existing.setRole("ADMIN");
        String originalHash = encoder.encode("OriginalAdmin123");
        existing.setPasswordHash(originalHash);

        new AdminInitializer(repo, encoder, "admin", VALID_INIT_PASSWORD).run(new DefaultApplicationArguments());

        verify(repo, never()).save(any());
        assertEquals(originalHash, existing.getPasswordHash());
        assertTrue(hasLog(Level.WARN, "已存在管理员"), allLogs());
        assertTrue(hasLog(Level.WARN, "残留 ADMIN_INIT_PASSWORD"), allLogs());
        assertFalse(allLogs().contains(VALID_INIT_PASSWORD), "日志不得包含密码明文");
    }

    @Test
    void existingAdminWithoutInitPasswordIsSilent() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole("ADMIN")).thenReturn(true);
        new AdminInitializer(repo, encoder, "admin", "").run(new DefaultApplicationArguments());
        verify(repo, never()).save(any());
        assertTrue(logs.list.isEmpty(), allLogs());
    }

    // ---------- JwtService fail-fast ----------

    private static ForesightProperties props(String secret) {
        return new ForesightProperties(
                new ForesightProperties.Jwt(secret, Duration.ofDays(7)),
                new ForesightProperties.Guest(Duration.ofDays(30)),
                new ForesightProperties.Cors(List.of("https://zhiweizj.site")),
                new ForesightProperties.Rules("classpath:rules/", true, true, new ForesightProperties.Level(3, 1, -1), 2));
    }

    private static void assertClearFailure(String secret) {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new JwtService(props(secret), 4));
        String m = ex.getMessage();
        assertTrue(m.contains("JWT_SECRET"), m);
        assertTrue(m.contains("32"), m);
        assertTrue(m.contains("64"), m);
        assertTrue(m.contains("环境文件"), m);
        if (secret != null && !secret.isBlank()) {
            assertFalse(m.contains(secret), "错误信息不得包含输入的密钥");
            assertFalse(m.contains(secret.trim()), "错误信息不得包含输入的密钥");
        }
    }

    @Test
    void jwtFailsFastWithClearMessageForBlankSecret() {
        assertClearFailure(null);
        assertClearFailure("");
        assertClearFailure("   ");
        // 生产配置 ${JWT_SECRET} 在环境变量缺失时可能被原样传入
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new JwtService(props("${JWT_SECRET}"), 4));
        assertTrue(ex.getMessage().contains("未配置"), ex.getMessage());
        assertFalse(ex.getMessage().contains("${"), ex.getMessage());
    }

    @Test
    void jwtFailsFastWithClearMessageForShortSecret() {
        assertClearFailure("short-secret-under-32-bytes");
        assertClearFailure("Zx9!Qw7#Kp2$Lm5");
        // 31 字节边界
        assertClearFailure("abcdefghijklmnopqrstuvwxyz01234");
    }

    @Test
    void jwtFailsFastWithClearMessageForKnownDevDefaults() {
        assertClearFailure("foresight-dev-only-secret-change-me-0123456789abcdef");
        assertClearFailure("my-app-change-me-0123456789abcdef0123456789");
        assertClearFailure("changeme");
    }

    @Test
    void jwtAcceptsStrongSecret() {
        assertDoesNotThrow(() -> new JwtService(props("prod-random-64-byte-key-9f8e7d6c5b4a32109f8e7d6c5b4a3210abcdef12"), 4));
    }

    @Test
    void missingJwtSecretPlaceholderGetsClearFailureAnalysis() {
        MissingJwtSecretFailureAnalyzer analyzer = new MissingJwtSecretFailureAnalyzer();
        FailureAnalysis fa = analyzer.analyze(new IllegalArgumentException(
                "Could not resolve placeholder 'JWT_SECRET' in value \"${JWT_SECRET}\""));
        assertNotNull(fa);
        assertTrue(fa.getDescription().contains("JWT_SECRET"));
        assertTrue(fa.getAction().contains("32"));
        assertTrue(fa.getAction().contains("环境文件"));
        assertNull(analyzer.analyze(new IllegalArgumentException("Could not resolve placeholder 'DB_URL' in value \"${DB_URL}\"")));
    }

    // ---------- application-prod.yml ----------

    @Test
    @SuppressWarnings("unchecked")
    void prodYamlBindsLoopbackEnablesFlywayAndHasNoSecretDefaults() throws Exception {
        Map<String, Object> root;
        try (InputStream in = getClass().getResourceAsStream("/application-prod.yml")) {
            assertNotNull(in, "application-prod.yml 应在 classpath 上");
            root = new Yaml().load(in);
        }
        Map<String, Object> server = (Map<String, Object>) root.get("server");
        assertEquals("${SERVER_ADDRESS:127.0.0.1}", server.get("address"));
        assertEquals("${SERVER_PORT:8080}", String.valueOf(server.get("port")));

        Map<String, Object> spring = (Map<String, Object>) root.get("spring");
        Map<String, Object> flyway = (Map<String, Object>) spring.get("flyway");
        assertEquals(Boolean.TRUE, flyway.get("enabled"));
        assertEquals("classpath:db/migration", flyway.get("locations"));
        Map<String, Object> jpa = (Map<String, Object>) spring.get("jpa");
        Map<String, Object> hibernate = (Map<String, Object>) jpa.get("hibernate");
        assertEquals("none", hibernate.get("ddl-auto"));

        Map<String, Object> ds = (Map<String, Object>) spring.get("datasource");
        assertEquals("${DB_URL}", ds.get("url"));
        assertEquals("${DB_USERNAME}", ds.get("username"));
        assertEquals("${DB_PASSWORD}", ds.get("password"));
        assertFalse(String.valueOf(ds.get("url")).contains("createDatabaseIfNotExist"));

        Map<String, Object> foresight = (Map<String, Object>) root.get("foresight");
        Map<String, Object> jwt = (Map<String, Object>) foresight.get("jwt");
        assertEquals("${JWT_SECRET}", jwt.get("secret"));

        Map<String, Object> app = (Map<String, Object>) root.get("app");
        Map<String, Object> admin = (Map<String, Object>) app.get("admin");
        assertEquals("${ADMIN_INIT_PASSWORD:}", admin.get("init-password"));
    }
}
