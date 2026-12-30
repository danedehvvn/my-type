package com.example.backend.service;

import com.example.backend.client.SmsSender;
import com.example.backend.model.dto.member.FindEmailRequestDto;
import com.example.backend.model.dto.member.ResetPasswordRequestDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.security.TokenManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountRecoveryServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final String NAME = "홍길동";
    private static final String EMAIL = "yaho@test.com";
    private static final String PHONE = "01012345678";

    private final Map<String, String> redis = new HashMap<>();
    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final SmsSender smsSender = mock(SmsSender.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final TokenManager tokenManager = mock(TokenManager.class);

    private Member member;
    private AccountRecoveryService service;

    @BeforeEach
    void setUp() {
        member = member(EMAIL);
        service = new AccountRecoveryService(memberRepository, smsSender, fakeRedis(), passwordEncoder, tokenManager,
                mock(ApplicationEventPublisher.class));
        when(memberRepository.findByPhoneIn(List.of(PHONE))).thenAnswer(_ -> List.of(member));
        when(passwordEncoder.encode("newPw123")).thenReturn("encodedNewPw");
    }

    private static Member member(String email) {
        Member member = Member.create(email, "oldPw", NAME, "닉네임", "FEMALE", LocalDate.of(1999, 1, 1), PHONE);
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        return member;
    }

    @SuppressWarnings("unchecked")
    private StringRedisTemplate fakeRedis() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(values);
        when(values.get(any())).thenAnswer(i -> redis.get(i.<String>getArgument(0)));
        when(values.setIfAbsent(any(), any(), any(Duration.class)))
                .thenAnswer(i -> redis.putIfAbsent(i.getArgument(0), i.getArgument(1)) == null);
        when(values.increment(any())).thenAnswer(i -> Long.valueOf(
                redis.merge(i.getArgument(0), "1", (a, b) -> String.valueOf(Long.parseLong(a) + 1))));
        doAnswer(i -> redis.put(i.getArgument(0), i.getArgument(1)))
                .when(values).set(any(), any(), any(Duration.class));
        when(template.delete(anyString())).thenAnswer(i -> redis.remove(i.<String>getArgument(0)) != null);
        when(template.delete(anyCollection())).thenAnswer(i -> {
            Collection<String> keys = i.getArgument(0);
            keys.forEach(redis::remove);
            return (long) keys.size();
        });
        return template;
    }

    private static FindEmailRequestDto findEmail(String code) {
        return new FindEmailRequestDto(NAME, "010-1234-5678", code);
    }

    private static ResetPasswordRequestDto reset(String code) {
        return new ResetPasswordRequestDto(EMAIL, PHONE, code, "newPw123");
    }

    private String sentCode() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(smsSender, atLeastOnce()).send(eq(PHONE), text.capture());
        Matcher matcher = Pattern.compile("\\d{6}").matcher(text.getValue());
        assertTrue(matcher.find());
        return matcher.group();
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private void passCooldown() {
        redis.keySet().removeIf(key -> key.contains(":cool:"));
    }

    private static String assertStatus(HttpStatus expected, Runnable action) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, action::run);
        assertEquals(expected, e.getStatusCode());
        return e.getReason();
    }

    @ParameterizedTest
    @CsvSource({"yaho@test.com,ya***@test.com", "ab@test.com,a***@test.com", "a@test.com,a***@test.com"})
    void 인증번호가_맞으면_가린_이메일을_돌려주고_번호는_버린다(String email, String masked) {
        member = member(email);
        service.sendFindEmailCode(findEmail(null));
        String code = sentCode();

        assertEquals(masked, service.findEmail(findEmail(code)).email());
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.findEmail(findEmail(code)));
    }

    @Test
    void 비밀번호를_바꾸고_다른_기기의_로그인_연장을_막는다() {
        service.sendResetPasswordCode(reset(null));

        service.resetPassword(reset(sentCode()));

        assertEquals("encodedNewPw", member.getPassword());
        verify(tokenManager).deleteRefreshToken(MEMBER_ID);
        verify(tokenManager, never()).blockMember(any());
    }

    @Test
    void 이메일_찾기용_번호로는_비밀번호를_바꿀_수_없다() {
        service.sendFindEmailCode(findEmail(null));
        String code = sentCode();

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.resetPassword(reset(code)));
        assertEquals("oldPw", member.getPassword());
    }

    @Test
    void 회원이_없거나_정보가_다르거나_탈퇴했으면_문자_없이_정상_응답한다() {
        service.sendFindEmailCode(new FindEmailRequestDto("다른이름", PHONE, null));
        service.sendResetPasswordCode(new ResetPasswordRequestDto("other@test.com", PHONE, null, null));
        service.sendFindEmailCode(new FindEmailRequestDto(NAME, "01099999999", null));
        passCooldown();
        member.withdraw();
        service.sendFindEmailCode(findEmail(null));

        verifyNoInteractions(smsSender);
    }

    @Test
    void 확인에_실패한_이유를_구분할_수_없다() {
        service.sendFindEmailCode(findEmail(null));
        String code = sentCode();

        String mismatch = assertStatus(HttpStatus.BAD_REQUEST, () -> service.findEmail(findEmail(wrong(code))));
        String noMember = assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.findEmail(new FindEmailRequestDto("다른이름", PHONE, code)));
        redis.clear();
        String expired = assertStatus(HttpStatus.BAD_REQUEST, () -> service.findEmail(findEmail(code)));

        assertEquals(mismatch, noMember);
        assertEquals(mismatch, expired);
    }

    @Test
    void 다섯_번_틀리면_맞는_번호도_쓸_수_없다() {
        service.sendResetPasswordCode(reset(null));
        String code = sentCode();

        for (int i = 0; i < 5; i++) {
            assertStatus(HttpStatus.BAD_REQUEST, () -> service.resetPassword(reset(wrong(code))));
        }

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.resetPassword(reset(code)));
        assertEquals("oldPw", member.getPassword());
    }

    @Test
    void 새_비밀번호가_비어_있으면_인증번호를_쓰지_않고_거절한다() {
        service.sendResetPasswordCode(reset(null));
        String code = sentCode();

        assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.resetPassword(new ResetPasswordRequestDto(EMAIL, PHONE, code, " ")));

        service.resetPassword(reset(code));
        assertEquals("encodedNewPw", member.getPassword());
    }

    @Test
    void 일분에_한_번_하루_열_번까지만_보낸다() {
        service.sendFindEmailCode(findEmail(null));
        assertStatus(HttpStatus.TOO_MANY_REQUESTS, () -> service.sendFindEmailCode(findEmail(null)));

        for (int i = 0; i < 9; i++) {
            passCooldown();
            service.sendFindEmailCode(findEmail(null));
        }
        passCooldown();
        assertStatus(HttpStatus.TOO_MANY_REQUESTS, () -> service.sendResetPasswordCode(reset(null)));
        verify(smsSender, times(10)).send(any(), any());
    }

    @Test
    void 필수_정보가_없거나_전화번호_형식이_틀리면_400() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.sendFindEmailCode(new FindEmailRequestDto(" ", PHONE, null)));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.sendFindEmailCode(new FindEmailRequestDto(NAME, null, null)));
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> service.sendResetPasswordCode(new ResetPasswordRequestDto(null, PHONE, null, null)));
        assertTrue(redis.isEmpty());
    }
}
