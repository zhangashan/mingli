package com.foresight.config;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/** 启动时若尚无管理员账号，则按配置创建初始管理员。 */
@Component
public class AdminInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public AdminInitializer(UserRepository users, PasswordEncoder encoder,
                            @Value("${app.admin.init-username:admin}") String username,
                            @Value("${app.admin.init-password:ForesightAdmin2026!}") String password) {
        this.users = users; this.encoder = encoder; this.username = username; this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRole("ADMIN")) return;
        String name = username == null || username.isBlank() ? "admin" : username.trim();
        if (password == null || password.length() < 6 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.warn("初始管理员密码长度不合法（须为6位以上且不超过72字节），未创建管理员账号");
            return;
        }
        if (users.existsByUsername(name)) {
            log.warn("用户名 {} 已被普通账号占用，未创建初始管理员账号，请更换 app.admin.init-username", name);
            return;
        }
        LocalDateTime now = Times.now();
        User u = new User();
        u.setUsername(name);
        u.setPasswordHash(encoder.encode(password));
        u.setNickname("管理员");
        u.setPrefChildrenSchool(ChildrenSchool.ZHENQUAN_GUANSHA);
        u.setRole("ADMIN");
        u.setStatus("ACTIVE");
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        users.save(u);
        log.info("已创建初始管理员账号：{}（密码来自 app.admin.init-password / 环境变量 ADMIN_INIT_PASSWORD，请登录后及时修改）", name);
    }
}
