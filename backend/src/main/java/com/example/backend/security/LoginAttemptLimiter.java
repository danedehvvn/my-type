package com.example.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

@Component
public class LoginAttemptLimiter {

    public static final int MAX_ACCOUNT_FAILURES = 5;

    private static final String ACCOUNT_PREFIX = "login:fail:account:";
    private static final String IP_PREFIX = "login:fail:ip:";
    private static final Duration WINDOW = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final int ipFailLimit;

    public LoginAttemptLimiter(StringRedisTemplate redisTemplate,
                               @Value("${login.ip-fail-limit:50}") int ipFailLimit) {
        this.redisTemplate = redisTemplate;
        this.ipFailLimit = ipFailLimit;
    }

    public void checkIp(String clientIp) {
        if (ipFailLimit <= 0) return;
        String failures = redisTemplate.opsForValue().get(IP_PREFIX + clientIp);
        if (failures != null && Long.parseLong(failures) >= ipFailLimit) throw blocked();
    }

    public long begin(Long memberId, String email) {
        long attempts = increment(accountKey(memberId, email));
        if (attempts > MAX_ACCOUNT_FAILURES) throw blocked();
        return attempts;
    }

    public void fail(Long memberId, String email, String clientIp, long attempts) {
        if (ipFailLimit > 0) increment(IP_PREFIX + clientIp);
        if (attempts >= MAX_ACCOUNT_FAILURES) {
            redisTemplate.expire(accountKey(memberId, email), WINDOW);
            throw blocked();
        }
    }

    public void succeed(Long memberId, String email) {
        redisTemplate.delete(accountKey(memberId, email));
    }

    private long increment(String key) {
        redisTemplate.opsForValue().setIfAbsent(key, "0", WINDOW);
        Long count = redisTemplate.opsForValue().increment(key);
        return count == null ? 1 : count;
    }

    private static String accountKey(Long memberId, String email) {
        if (memberId != null) return ACCOUNT_PREFIX + memberId;
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
            return ACCOUNT_PREFIX + "unknown:" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseStatusException blocked() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "로그인 실패 횟수를 초과했습니다. 10분 후에 다시 시도해 주세요.");
    }
}
