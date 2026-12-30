package com.example.backend.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class CookieManager {

    public static final String ACCESS_COOKIE = "accessToken";
    public static final String REFRESH_COOKIE = "refreshToken";

    private final JwtProvider jwtProvider;

    public CookieManager(JwtProvider jwtProvider) {
        this.jwtProvider = jwtProvider;
    }

    public ResponseCookie accessCookie(String accessToken) {
        return ResponseCookie.from(ACCESS_COOKIE, accessToken)
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMillis(jwtProvider.getAccessExpirationMs()))
                .build();
    }

    public ResponseCookie refreshCookie(String refreshToken) {
        return ResponseCookie.from(REFRESH_COOKIE, refreshToken)
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(Duration.ofMillis(jwtProvider.getRefreshExpirationMs()))
                .build();
    }

    // 로그아웃 혹은 쿠키의 삭제처리가 필요할 때 호출하여 해당 쿠키를 만료시킨다.
    public ResponseCookie expiredCookie(String name, String path) {
        return ResponseCookie.from(name, "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path(path)
                .maxAge(0)
                .build();
    }
}
