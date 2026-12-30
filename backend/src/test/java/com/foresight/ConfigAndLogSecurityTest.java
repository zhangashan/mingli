package com.foresight;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.foresight.config.AdminInitializer;
import com.foresight.config.PhoneMaskingConverter;
import com.foresight.config.PhoneMaskingThrowableConverter;
import com.foresight.config.ProdDatabaseEnvironmentPostProcessor;
import com.foresight.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** SEC-01、SEC-03、SEC-08：管理员初始化、生产数据库配置与日志脱敏。 */
class ConfigAndLogSecurityTest {

    @SuppressWarnings("unchecked")
    private static void flatten(String prefix, Map<String, Object> map, Map<String, Object> out) {
        for (var e : map.entrySet()) {
            String key = prefix.isEmpty() ? e.getKey() : prefix + "." + e.getKey();
            if (e.getValue() instanceof Map<?, ?> child) flatten(key, (Map<String, Object>) child, out);
            else out.put(key, e.getValue());
        }
    }

    private static Map<String, Object> yaml(String name) throws Exception {
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources", name))) {
            Map<String, Object> root = new Yaml().load(in);
            Map<String, Object> out = new LinkedHashMap<>();
            flatten("", root, out);
            return out;
        }
    }

    private static MockEnvironment environment(boolean prod, Map<String, String> vars) throws Exception {
        Map<String, Object> merged = new LinkedHashMap<>(yaml("application.yml"));
        if (prod) merged.putAll(yaml("application-prod.yml"));
        MockEnvironment env = new MockEnvironment();
        merged.forEach((k, v) -> { if (v != null) env.setProperty(k, String.valueOf(v)); });
        vars.forEach(env::setProperty);
        if (prod) env.setActiveProfiles("prod");
        return env;
    }

    private static Map<String, String> productionDb() {
        return new LinkedHashMap<>(Map.of(
                "DB_URL", "jdbc:mysql://127.0.0.1:3306/foresight?useSSL=false",
                "DB_USERNAME", "foresight_app",
                "DB_PASSWORD", "TestDatabasePass2026"));
    }

    private static void validate(MockEnvironment env) {
        new ProdDatabaseEnvironmentPostProcessor().postProcessEnvironment(env, null);
    }

    @Test
    void adminInitialPasswordHasNoDefaultValue() throws Exception {
        for (String file : new String[]{"application.yml", "application-prod.yml"}) {
            assertEquals("${ADMIN_INIT_PASSWORD:}", yaml(file).get("app.admin.init-password"));
        }
        for (boolean prod : new boolean[]{false, true}) {
            assertEquals("", environment(prod, Map.of()).getProperty("app.admin.init-password"));
            assertEquals("InitAdmin2026x", environment(prod, Map.of("ADMIN_INIT_PASSWORD", "InitAdmin2026x"))
                    .getProperty("app.admin.init-password"));
        }
    }

    private static AdminInitializer initializer(UserRepository repo, PasswordEncoder encoder, String password, boolean prod) {
        AdminInitializer init = new AdminInitializer(repo, encoder, "admin", password);
        MockEnvironment env = new MockEnvironment();
        if (prod) env.setActiveProfiles("prod");
        init.setEnvironment(env);
        return init;
    }

    @Test
    void missingPasswordNeverCreatesAdminAndFailsInProduction() {
        for (String blank : new String[]{null, "", "   "}) {
            UserRepository repo = mock(UserRepository.class);
            PasswordEncoder encoder = mock(PasswordEncoder.class);

            assertDoesNotThrow(() -> initializer(repo, encoder, blank, false).run(new DefaultApplicationArguments()));
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> initializer(repo, encoder, blank, true).run(new DefaultApplicationArguments()));
            assertTrue(ex.getMessage().contains("ADMIN_INIT_PASSWORD"));

            verify(repo, never()).save(any());
            verify(encoder, never()).encode(any());
        }
    }

    @Test
    void productionCreatesInitialAdminWithConfiguredStrongPassword() {
        UserRepository repo = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenReturn("encoded");
        initializer(repo, encoder, "InitAdmin2026x", true).run(new DefaultApplicationArguments());
        verify(encoder).encode("InitAdmin2026x");
        verify(repo).save(any());
    }

    @Test
    void existingAdminIsNeverChangedInAnyProfile() {
        for (boolean prod : new boolean[]{false, true}) {
            for (String password : new String[]{null, "", "InitAdmin2026x", "123456"}) {
                UserRepository repo = mock(UserRepository.class);
                PasswordEncoder encoder = mock(PasswordEncoder.class);
                when(repo.existsByRole("ADMIN")).thenReturn(true);

                assertDoesNotThrow(() -> initializer(repo, encoder, password, prod).run(new DefaultApplicationArguments()));

                verify(repo).existsByRole("ADMIN");
                verifyNoMoreInteractions(repo);
                verifyNoInteractions(encoder);
            }
        }
    }

    @Test
    void localDevelopmentKeepsDefaultDatabaseConfiguration() throws Exception {
        MockEnvironment env = environment(false, Map.of());
        assertEquals("root", env.getProperty("spring.datasource.username"));
        assertEquals("", env.getProperty("spring.datasource.password"));
        assertTrue(env.getProperty("spring.datasource.url").startsWith("jdbc:mysql://127.0.0.1:3306/foresight?"));
        assertDoesNotThrow(() -> validate(env));
    }

    @Test
    void productionUsesExplicitDatabaseCredentials() throws Exception {
        Map<String, String> vars = productionDb();
        MockEnvironment env = environment(true, vars);
        assertDoesNotThrow(() -> validate(env));
        assertEquals(vars.get("DB_URL"), env.getProperty("spring.datasource.url"));
        assertEquals(vars.get("DB_USERNAME"), env.getProperty("spring.datasource.username"));
        assertEquals(vars.get("DB_PASSWORD"), env.getProperty("spring.datasource.password"));

        Map<String, Object> prod = yaml("application-prod.yml");
        assertEquals("${DB_URL}", prod.get("spring.datasource.url"));
        assertEquals("${DB_USERNAME}", prod.get("spring.datasource.username"));
        assertEquals("${DB_PASSWORD}", prod.get("spring.datasource.password"));
    }

    @Test
    void productionFailsWhenDatabaseConfigurationIsMissingOrBlank() throws Exception {
        for (String name : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            for (String invalid : new String[]{null, "", "   ", "${" + name + "}"}) {
                Map<String, String> vars = productionDb();
                if (invalid == null) vars.remove(name);
                else vars.put(name, invalid);
                MockEnvironment env = environment(true, vars);
                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> validate(env));
                assertTrue(ex.getMessage().contains(name), ex.getMessage());
                assertFalse(ex.getMessage().contains("TestDatabasePass2026"));
                assertFalse(ex.getMessage().contains("foresight_app"));
            }
        }
    }

    @Test
    void productionDatabaseValidatorIsRegistered() {
        assertTrue(SpringFactoriesLoader.loadFactoryNames(EnvironmentPostProcessor.class, getClass().getClassLoader())
                .contains(ProdDatabaseEnvironmentPostProcessor.class.getName()));
    }

    private static void masked(String input, String expected) {
        assertEquals(expected, PhoneMaskingConverter.mask(input));
    }

    @Test
    void masksTokensPasswordsAndAuthorizationHeaders() {
        masked("login password=abc123 token=tok123 user=bob", "login password=**** token=**** user=bob");
        masked("{\"password\":\"p a\\\"ss,word\",\"accessToken\":\"abc.def\",\"name\":\"bob\"}", "{\"password\":\"****\",\"accessToken\":\"****\",\"name\":\"bob\"}");
        masked("{'refresh_token': 'refresh secret', 'x': 1}", "{'refresh_token': '****', 'x': 1}");
        masked("{\\\"password\\\":\\\"my secret\\\",\\\"ok\\\":1}", "{\\\"password\\\":\\\"****\\\",\\\"ok\\\":1}");
        masked("密码：秘密123，下一步", "密码：****，下一步");
        masked("DB_PASSWORD=abcd ADMIN_INIT_PASSWORD=InitAdmin2026x", "DB_PASSWORD=**** ADMIN_INIT_PASSWORD=****");
        masked("/api?access_token=abc%2Fdef&page=2", "/api?access_token=****&page=2");
        masked("Authorization: Basic dXNlcjpwYXNz\nnext", "Authorization: ****\nnext");
        masked("headers={Authorization=[Bearer xyz], Accept=[json]}", "headers={Authorization=[****], Accept=[json]}");
        masked("{\"authorization\":\"Bearer xyz\",\"x\":1}", "{\"authorization\":\"****\",\"x\":1}");
        masked("sent Bearer opaque-credential", "sent Bearer ****");
        masked("jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature", "jwt ****");
        masked("Authorization: Digest username=\"a\", response=\"secret\"", "Authorization: ****");
    }

    @Test
    void preservesPhoneMaskingAndOrdinaryMessages() {
        assertNull(PhoneMaskingConverter.mask(null));
        assertEquals("", PhoneMaskingConverter.mask(""));
        masked("phone 16512341234 end", "phone 165****1234 end");
        masked("123456789012345", "123456789012345");
        String normal = "SECURITY_EVENT action=login userId=3 tokenVersion=2";
        masked(normal, normal);
        String once = PhoneMaskingConverter.mask("password=abc Authorization: Bearer xyz 16512341234");
        masked(once, once);
    }

    @Test
    void logConvertersMaskMessagesAndExceptionStacks() throws Exception {
        LoggerContext context = new LoggerContext();
        try {
            ch.qos.logback.classic.Logger logger = context.getLogger("mask-test");
            RuntimeException error = new RuntimeException(
                    "password=ExceptionPass1 token=ExceptionToken1 16512341234",
                    new IllegalArgumentException("Authorization: Bearer CauseToken1"));
            LoggingEvent event = new LoggingEvent("test", logger, Level.ERROR,
                    "密码={} {}", error, new Object[]{"MessagePass1", "16512341234"});
            event.setCallerData(new StackTraceElement[0]);

            PhoneMaskingConverter message = new PhoneMaskingConverter();
            message.setContext(context);
            message.start();
            PhoneMaskingThrowableConverter stack = new PhoneMaskingThrowableConverter();
            stack.setContext(context);
            stack.start();

            String m = message.convert(event);
            String s = stack.convert(event);
            assertEquals("密码=**** 165****1234", m);
            for (String secret : new String[]{"ExceptionPass1", "ExceptionToken1", "CauseToken1", "16512341234"}) {
                assertFalse(s.contains(secret), s);
            }
            assertTrue(s.contains("165****1234"), s);
            assertTrue(s.contains("RuntimeException"), s);

            String xml = Files.readString(Path.of("src/main/resources/logback-spring.xml"));
            assertTrue(xml.contains("com.foresight.config.PhoneMaskingConverter"));
            assertTrue(xml.contains("com.foresight.config.PhoneMaskingThrowableConverter"));
            assertTrue(xml.contains("%maskPhone%n%maskEx"));
        } finally {
            context.stop();
        }
    }
}
