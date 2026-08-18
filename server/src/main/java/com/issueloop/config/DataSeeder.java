package com.issueloop.config;

import com.issueloop.entity.User;
import com.issueloop.enums.Role;
import com.issueloop.mapper.UserMapper;
import com.issueloop.security.PasswordHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 种子账号（可选，默认开启）：
 * ① app.seed.enabled=false 可整体关闭；
 * ② 开启时也仅在用户表为空的库上生效（幂等，非空跳过）。
 * 账号：inspector（检查人）+ rectifier1/rectifier2（整改人），密码均 123456；不种示例问题。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;

    @Value("${app.seed.enabled:true}")
    private boolean seedEnabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            log.info("种子账号未启用（app.seed.enabled=false），跳过");
            return;
        }
        Long existing = userMapper.selectCount(null);
        if (existing != null && existing > 0) {
            log.info("用户表已有 {} 个账号，跳过种子初始化", existing);
            return;
        }
        String hashed = passwordHasher.hash("123456");
        insert("inspector", "检查人甲", Role.INSPECTOR, hashed);
        insert("rectifier1", "整改人甲", Role.RECTIFIER, hashed);
        insert("rectifier2", "整改人乙", Role.RECTIFIER, hashed);
        log.info("种子账号创建完成: inspector/rectifier1/rectifier2, 默认密码 123456");
    }

    private void insert(String username, String realName, Role role, String hashed) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(hashed);
        user.setRealName(realName);
        user.setRole(role.getCode());
        userMapper.insert(user);
        log.info("种子用户: id={}, username={}, role={}", user.getId(), username, role.getDesc());
    }
}
