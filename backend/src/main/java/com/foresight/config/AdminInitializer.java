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
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 首次启动初始管理员初始化。
 * <ul>
 *   <li>库中无 ADMIN 且配置了符合强密码策略的 ADMIN_INIT_PASSWORD：创建初始管理员（用户名取 ADMIN_INIT_USERNAME，默认 admin）。</li>
 *   <li>库中无 ADMIN 且未配置 ADMIN_INIT_PASSWORD：生产环境拒绝启动；其他环境输出 WARN，说明如何配置以完成首次初始化。</li>
 *   <li>库中已有 ADMIN 且环境中仍残留 ADMIN_INIT_PASSWORD：不覆盖已有管理员，输出 WARN 提醒移除该环境变量。</li>
 * </ul>
 * 绝不使用硬编码默认密码，任何分支的日志都不输出密码明文。
 */
@Component
public class AdminInitializer implements ApplicationRunner, EnvironmentAware {
    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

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
        boolean passwordConfigured = password != null && !password.isBlank();
        if (users.existsByRole("ADMIN")) {
            if (passwordConfigured) {
                log.warn("库中已存在管理员账号，已跳过初始管理员创建，不会覆盖已有管理员的密码。"
                        + "环境中仍残留 ADMIN_INIT_PASSWORD，请尽快从环境文件（生产环境为 /etc/foresight/foresight.env）中删除该变量并重启服务。");
            }
            return;
        }
        if (!passwordConfigured) {
            if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("生产环境库中尚无管理员（ADMIN）账号，且未配置 ADMIN_INIT_PASSWORD，拒绝启动。"
                        + "请在 /etc/foresight/foresight.env 中临时设置符合强密码策略的 ADMIN_INIT_PASSWORD 后重启服务。");
            }
            log.warn("库中尚无管理员（ADMIN）账号，且未配置 ADMIN_INIT_PASSWORD，未创建初始管理员。"
                    + "如需完成首次初始化，请在环境文件中临时设置 ADMIN_INIT_PASSWORD=<符合策略的强密码>"
                    + "（可选 ADMIN_INIT_USERNAME=<初始管理员用户名>，默认 admin；密码须至少 8 位、同时包含字母与数字、UTF-8 不超过 72 字节），"
                    + "然后重启服务；初始化成功后请删除 ADMIN_INIT_PASSWORD 并登录修改密码。");
            return;
        }
        if (!PasswordPolicy.isValid(password)) {
            log.warn("ADMIN_INIT_PASSWORD 不符合强密码策略（须至少 8 位、同时包含字母与数字、UTF-8 不超过 72 字节），"
                    + "已拒绝创建初始管理员账号。请更换为符合策略的强密码后重启服务。");
            return;
        }
        String name = username == null || username.isBlank() ? "admin" : username.trim();
        if (users.existsByUsername(name)) {
            log.warn("用户名 {} 已被普通账号占用，未创建初始管理员账号，请更换 ADMIN_INIT_USERNAME（app.admin.init-username）后重启服务。", name);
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
        log.info("初始管理员账号 {} 初始化成功（密码来自环境变量 ADMIN_INIT_PASSWORD）。"
                + "请尽快从环境文件中删除 ADMIN_INIT_PASSWORD 并重启服务，并在首次登录后修改管理员密码。", name);
    }
}
