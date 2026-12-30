package com.example.backend.security;

import com.example.backend.exception.InvalidTokenException;
import com.example.backend.model.dto.member.MemberResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.enums.RestrictionType;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.model.repository.MemberRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class TokenManager {

    public static final String REFRESH_PREFIX = "RT:";

    private final StringRedisTemplate redisTemplate;
    private final JwtProvider jwtProvider;
    private final MemberRepository memberRepository;
    private final MemberRestrictionRepository memberRestrictionRepository;

    @Autowired
    public TokenManager(StringRedisTemplate redisTemplate, JwtProvider jwtProvider, MemberRepository memberRepository,
                        MemberRestrictionRepository memberRestrictionRepository) {
        this.redisTemplate = redisTemplate;
        this.jwtProvider = jwtProvider;
        this.memberRepository = memberRepository;
        this.memberRestrictionRepository = memberRestrictionRepository;
    }

    public void deleteRefreshToken(Long memberId) {
        redisTemplate.delete(REFRESH_PREFIX + memberId);
    }

    public void blacklistAccessToken(String accessToken) {
        if (accessToken != null && jwtProvider.isValid(accessToken)) {
            long remaining = jwtProvider.getRemainingMillis(accessToken);
            if (remaining > 0) {
                redisTemplate.opsForValue().set(JwtAuthenticationFilter.BLACKLIST_PREFIX + accessToken,
                        "revoked", Duration.ofMillis(remaining));
            }
        }
    }

    /**
     * 탈퇴한 회원의 모든 access 토큰을 막는다. 이미 발급된 토큰이 전부 만료될 때까지만 기록을 남긴다.
     */
    public void blockMember(Long memberId) {
        redisTemplate.opsForValue().set(JwtAuthenticationFilter.WITHDRAWN_PREFIX + memberId,
                "withdrawn", Duration.ofMillis(jwtProvider.getAccessExpirationMs()));
    }

    public void revokeIssuedTokens(Long memberId) {
        redisTemplate.opsForValue().set(JwtAuthenticationFilter.PASSWORD_CHANGED_PREFIX + memberId,
                String.valueOf(System.currentTimeMillis()), Duration.ofMillis(jwtProvider.getAccessExpirationMs()));
    }

    public TokenResult reissue(String refreshToken) {
        if (refreshToken == null) {
            throw new InvalidTokenException("로그인이 필요합니다.");
        }

        Long memberId;
        try {
            Claims claims = jwtProvider.parseClaims(refreshToken);
            memberId = Long.valueOf(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("토큰이 만료되었습니다. 다시 로그인해 주세요.");
        }

        String saved = redisTemplate.opsForValue().get(TokenManager.REFRESH_PREFIX + memberId);
        if (!refreshToken.equals(saved)) {
            throw new InvalidTokenException("토큰이 만료되었습니다. 다시 로그인해 주세요.");
        }

        Member member = memberRepository.findById(memberId).orElseThrow(() -> new InvalidTokenException("존재하지 않는 회원입니다."));
        if (member.getStatus() != MemberStatus.ACTIVE)
            throw new InvalidTokenException("존재하지 않는 회원입니다.");
        return issueTokens(member);
    }

    public TokenResult issueTokens(Member member) {
        // 로그인, 재발급, 회원정보 변경 시 발급하는 토큰에 동일한 기준을 적용한다.
        memberRestrictionRepository.findFinalRestriction(
                LocalDateTime.now(), member.getId(), RestrictionType.SUSPENSION
        ).ifPresent(restriction -> {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    String.format("운영 정책 위반으로 서비스 이용이 정지된 계정입니다.\n제재 사유: %s\n이용 재개 일시: %s",
                            restriction.getReason(),
                            restriction.getEndAt().format(DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss"))));
        });

        String accessToken = jwtProvider.createAccessToken(member);
        String refreshToken = jwtProvider.createRefreshToken(member);

        redisTemplate.opsForValue().set(TokenManager.REFRESH_PREFIX + member.getId(), refreshToken, Duration.ofMillis(jwtProvider.getRefreshExpirationMs()));

        return new TokenResult(accessToken, refreshToken, MemberResponseDto.from(member));
    }
}
