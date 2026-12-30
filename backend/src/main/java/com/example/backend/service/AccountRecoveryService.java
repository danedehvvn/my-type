package com.example.backend.service;

import com.example.backend.client.SmsSender;
import com.example.backend.model.dto.member.FindEmailRequestDto;
import com.example.backend.model.dto.member.FindEmailResponseDto;
import com.example.backend.model.dto.member.ResetPasswordRequestDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.security.MemberSessionsRevoked;
import com.example.backend.security.TokenManager;
import com.example.backend.util.PasswordValidator;
import com.example.backend.util.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

@Service
@RequiredArgsConstructor
public class AccountRecoveryService {

    private enum Purpose {FIND_EMAIL, RESET_PASSWORD}

    private static final String KEY_PREFIX = "recovery:";
    private static final Duration CODE_TTL = Duration.ofMinutes(3);
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private static final Duration DAILY_WINDOW = Duration.ofDays(1);
    private static final int MAX_TRIES = 5;
    private static final int MAX_DAILY_SENDS = 10;   // 새 번호를 계속 받아 끝없이 대입하는 것을 막는다
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberRepository memberRepository;
    private final SmsSender smsSender;
    private final StringRedisTemplate redisTemplate;
    private final PasswordEncoder passwordEncoder;
    private final TokenManager tokenManager;
    private final ApplicationEventPublisher events;

    public void sendFindEmailCode(FindEmailRequestDto request) {
        sendCode(Purpose.FIND_EMAIL, request.phone(), hasName(request.name()));
    }

    public FindEmailResponseDto findEmail(FindEmailRequestDto request) {
        Member member = verifyCode(Purpose.FIND_EMAIL, request.phone(), hasName(request.name()), request.code());
        return new FindEmailResponseDto(maskEmail(member.getEmail()));
    }

    public void sendResetPasswordCode(ResetPasswordRequestDto request) {
        sendCode(Purpose.RESET_PASSWORD, request.phone(), hasEmail(request.email()));
    }

    @Transactional
    public void resetPassword(ResetPasswordRequestDto request) {
        // 입력 실수로 인증번호를 써 버리지 않도록 먼저 확인한다
        PasswordValidator.validate(request.newPassword());
        Member member = verifyCode(Purpose.RESET_PASSWORD, request.phone(), hasEmail(request.email()), request.code());
        member.change(null, passwordEncoder.encode(request.newPassword()));
        tokenManager.deleteRefreshToken(member.getId());
        tokenManager.revokeIssuedTokens(member.getId());
        events.publishEvent(new MemberSessionsRevoked(member.getId()));
    }

    private void sendCode(Purpose purpose, String rawPhone, Predicate<Member> matches) {
        String phone = normalizePhone(rawPhone);
        // 회원이 있을 때만 제한하면 가입 여부가 드러나므로 조회하기 전에 확인한다
        checkSendLimit(purpose, phone);

        findMember(phone, matches).ifPresent(member -> {
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            redisTemplate.delete(triesKey(purpose, member.getId()));
            redisTemplate.opsForValue().set(codeKey(purpose, member.getId()), code, CODE_TTL);
            smsSender.send(member.getPhone(), "[취향저격] 인증번호 " + code + " (3분 안에 입력해 주세요)");
        });
    }

    private void checkSendLimit(Purpose purpose, String phone) {
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + "cool:" + purpose + ":" + phone, "1", COOLDOWN);
        if (!Boolean.TRUE.equals(first)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "1분 후에 다시 요청해 주세요.");
        }

        String dailyKey = KEY_PREFIX + "daily:" + phone;
        redisTemplate.opsForValue().setIfAbsent(dailyKey, "0", DAILY_WINDOW);
        Long sends = redisTemplate.opsForValue().increment(dailyKey);
        if (sends != null && sends > MAX_DAILY_SENDS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "오늘 요청할 수 있는 횟수를 초과했습니다.");
        }
    }

    private Member verifyCode(Purpose purpose, String rawPhone, Predicate<Member> matches, String code) {
        Member member = findMember(normalizePhone(rawPhone), matches).orElseThrow(this::invalidCode);
        String codeKey = codeKey(purpose, member.getId());
        String triesKey = triesKey(purpose, member.getId());

        String saved = redisTemplate.opsForValue().get(codeKey);
        if (saved == null) throw invalidCode();

        // 동시에 여러 번 시도해도 5번을 넘지 못하도록 비교하기 전에 횟수부터 늘린다
        Long tries = redisTemplate.opsForValue().increment(triesKey);
        redisTemplate.expire(triesKey, CODE_TTL);
        if (tries != null && tries > MAX_TRIES) {
            redisTemplate.delete(codeKey);
            throw invalidCode();
        }
        if (code == null || !saved.equals(code.trim())) throw invalidCode();

        redisTemplate.delete(List.of(codeKey, triesKey));
        return member;
    }

    private Optional<Member> findMember(String phone, Predicate<Member> matches) {
        return memberRepository.findByPhoneIn(List.of(phone)).stream()
                .filter(member -> member.getStatus() == MemberStatus.ACTIVE)
                .filter(matches)
                .findFirst();
    }

    private static Predicate<Member> hasName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름을 입력해 주세요.");
        }
        return member -> name.trim().equals(member.getName());
    }

    private static Predicate<Member> hasEmail(String email) {
        if (!StringUtils.hasText(email)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이메일을 입력해 주세요.");
        }
        return member -> email.trim().equalsIgnoreCase(member.getEmail());
    }

    private static String normalizePhone(String phone) {
        String digits = PhoneNumbers.normalize(phone);
        if (!PhoneNumbers.isValid(digits)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "전화번호 형식이 올바르지 않습니다.");
        }
        return digits;
    }

    private static String maskEmail(String email) {
        int at = Math.max(email.indexOf('@'), 0);
        int shown = at > 2 ? 2 : Math.min(at, 1);
        return email.substring(0, shown) + "***" + (at > 0 ? email.substring(at) : "");
    }

    private static String codeKey(Purpose purpose, Long memberId) {
        return KEY_PREFIX + "code:" + purpose + ":" + memberId;
    }

    private static String triesKey(Purpose purpose, Long memberId) {
        return KEY_PREFIX + "tries:" + purpose + ":" + memberId;
    }

    private ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "입력한 정보나 인증번호가 올바르지 않거나, 인증번호가 만료됐습니다.");
    }
}
