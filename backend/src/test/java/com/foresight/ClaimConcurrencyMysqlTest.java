package com.foresight;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * 在真实 MySQL 8 上跑并发认领。默认跳过；设置 TEST_MYSQL_URL（指向可随意写入的独立测试库）、
 * TEST_MYSQL_USER、TEST_MYSQL_PASSWORD 后启用。
 */
@EnabledIfEnvironmentVariable(named = "TEST_MYSQL_URL", matches = "jdbc:mysql:.+")
class ClaimConcurrencyMysqlTest extends ClaimConcurrencyTest {
    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> System.getenv("TEST_MYSQL_URL"));
        r.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_MYSQL_USER", "root"));
        r.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_MYSQL_PASSWORD", ""));
        r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        r.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.MySQLDialect");
    }

    @Override int rounds() { return 20; }
}
