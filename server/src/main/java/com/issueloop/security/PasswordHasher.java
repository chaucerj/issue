package com.issueloop.security;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Component;

/**
 * BCrypt 密码哈希（jbcrypt，强度 10）。绝不打日志输出密码。
 */
@Component
public class PasswordHasher {

    private static final int LOG_ROUNDS = 10;

    public String hash(String rawPassword) {
        return BCrypt.hashpw(rawPassword, BCrypt.gensalt(LOG_ROUNDS));
    }

    public boolean matches(String rawPassword, String hashed) {
        return rawPassword != null && hashed != null && BCrypt.checkpw(rawPassword, hashed);
    }
}
