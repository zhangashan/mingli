package com.foresight.config;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.repository.UserRepository;
import com.foresight.security.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 启动时若尚无管理员账号，仅当显式配置了符合强密码策略的 app.admin.init-password / ADMIN_INIT_PASSWORD 时创建初始管理员。
 * 未配置时静默跳过，绝不使用硬编码默认密码。
 */
@Component
public class AdminInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public AdminInitializer(UserRepository users, PasswordEncoder encoder,
                            @Value("${app.admin.init-username:admin}") String username,
                            @Value("${app.admin.init-password:}") String password) {
        this.users = users; this.encoder = encoder; this.username = username; this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRole("ADMIN")) return;
        if (password == null || password.isBlank()) {
            log.info("未配置 app.admin.init-password / ADMIN_INIT_PASSWORD，跳过初始管理员账号创建");
            return;
        }
        if (!PasswordPolicy.isValid(password)) {
            log.warn("初始管理员密码不符合强密码策略（须8–64位且同时包含字母与数字，UTF-8不超过72字节），已拒绝创建初始管理员账号");
            return;
        }
        String name = username == null || username.isBlank() ? "admin" : username.trim();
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
        u.setTokenVersion(0);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        users.save(u);
        log.info("已创建初始管理员账号：{}（密码来自环境变量 ADMIN_INIT_PASSWORD，请登录后及时修改）", name);
    }
}
