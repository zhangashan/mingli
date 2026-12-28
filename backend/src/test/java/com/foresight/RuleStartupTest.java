package com.foresight;

import com.foresight.exception.RuleLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.nio.file.*;

import static org.junit.jupiter.api.Assertions.*;

class RuleStartupTest {
    @Test
    void applicationRefusesToStartWithoutCitations(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("manifest.json"), "{\"ruleSetVersion\":\"x\",\"files\":[\"r.json\"]}");
        Files.writeString(dir.resolve("r.json"), "[{\"id\":\"BAD-001\",\"citations\":[]}]");
        Throwable t = assertThrows(Throwable.class, () -> new SpringApplicationBuilder(ForesightApplication.class)
                .profiles("test")
                .run("--server.port=0", "--foresight.rules.location=" + dir.toUri(), "--foresight.rules.verify-sources=false",
                        "--spring.datasource.url=jdbc:h2:mem:startup;MODE=MySQL;DATABASE_TO_LOWER=TRUE"));
        while (t != null && !(t instanceof RuleLoadException)) t = t.getCause();
        assertNotNull(t);
        assertTrue(t.getMessage().contains("BAD-001"));
    }
}
