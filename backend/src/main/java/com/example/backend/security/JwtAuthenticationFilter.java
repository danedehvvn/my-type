package com.example.backend.security;

import com.example.backend.model.enums.RestrictionType;
import com.example.backend.model.repository.MemberRestrictionRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String BLACKLIST_PREFIX = "BL:";
    public static final String WITHDRAWN_PREFIX = "WD:";
    public static final String PASSWORD_CHANGED_PREFIX = "PW:";

    private final JwtProvider jwtProvider;
    private final StringRedisTemplate redisTemplate;
    private final MemberRestrictionRepository memberRestrictionRepository;

    public JwtAuthenticationFilter(JwtProvider jwtProvider, StringRedisTemplate redisTemplate,
                                   MemberRestrictionRepository memberRestrictionRepository) {
        this.jwtProvider = jwtProvider;
        this.redisTemplate = redisTemplate;
        this.memberRestrictionRepository = memberRestrictionRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response
            , FilterChain filterChain) throws ServletException, IOException {

        String token = null;
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (CookieManager.ACCESS_COOKIE.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                    token = cookie.getValue();
                    break;
                }
            }
        }
        if (token != null && !isBlackListed(token)) {
            try {
                Claims claims = jwtProvider.parseClaims(token);
                Long memberId = Long.valueOf(claims.getSubject());
                String role = claims.get("role", String.class);

                if (!isWithdrawn(memberId) && !isIssuedBeforePasswordChange(memberId, claims)
                        && memberRestrictionRepository.findFinalRestriction(
                        LocalDateTime.now(), memberId, RestrictionType.SUSPENSION).isEmpty()) {
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            memberId, null, List.of(new SimpleGrantedAuthority(role)));
                    SecurityContextHolder.getContextHolderStrategy().getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isBlackListed(String token) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + token));
    }

    /** 탈퇴한 회원이면 다른 기기에서 발급받은 토큰도 인정하지 않는다. */
    private boolean isWithdrawn(Long memberId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(WITHDRAWN_PREFIX + memberId));
    }

    private boolean isIssuedBeforePasswordChange(Long memberId, Claims claims) {
        String key = PASSWORD_CHANGED_PREFIX + memberId;
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) return false;
        String changedAt = redisTemplate.opsForValue().get(key);
        return changedAt != null && jwtProvider.getIssuedAtMillis(claims) < Long.parseLong(changedAt);
    }

}
