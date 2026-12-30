package com.example.backend.service;

import com.example.backend.model.dto.member.MemberLoginDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.enums.RestrictionType;
import com.example.backend.model.repository.ChatMessageRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.security.JwtProvider;
import com.example.backend.security.LoginAttemptLimiter;
import com.example.backend.security.TokenManager;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SuspensionTest {
    @Mock private MemberRepository members;
    @Mock private MemberRestrictionRepository restrictions;
    @Mock private PasswordEncoder encoder;
    @Mock private JwtProvider jwt;
    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> values;
    @Mock private ChatMessageRepository messages;
    @InjectMocks private ChatRoomService chat;

    private void suspend() {
        MemberRestriction restriction = MemberRestriction.builder()
                .restrictionType(RestrictionType.SUSPENSION)
                .reason("사칭").endAt(LocalDateTime.now().plusDays(3)).build();
        when(restrictions.findFinalRestriction(any(), eq(2L), eq(RestrictionType.SUSPENSION)))
                .thenReturn(Optional.of(restriction));
    }

    @Test
    void 정지_계정은_로그인과_유효한_토큰의_재발급을_모두_거부한다() {
        suspend();
        TokenManager tokens = new TokenManager(redis, jwt, members, restrictions);
        AuthService auth = new AuthService(encoder, members, null, jwt, tokens, null, null,
                mock(LoginAttemptLimiter.class));
        Member member = Member.create("a@test.com", "hash", "회원", "닉네임", "FEMALE",
                LocalDate.of(1999, 1, 1), "01000000000");
        ReflectionTestUtils.setField(member, "id", 2L);
        when(members.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(encoder.matches("pw", "hash")).thenReturn(true);
        ResponseStatusException login = assertThrows(ResponseStatusException.class,
                () -> auth.login(new MemberLoginDto(member.getEmail(), "pw"), "127.0.0.1"));
        assertEquals(HttpStatus.FORBIDDEN, login.getStatusCode());
        assertTrue(login.getReason().contains("사칭"));
        assertTrue(login.getReason().contains("이용 재개 일시"));

        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("2");
        when(jwt.parseClaims("refresh")).thenReturn(claims);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(TokenManager.REFRESH_PREFIX + 2)).thenReturn("refresh");
        when(members.findById(2L)).thenReturn(Optional.of(member));
        ResponseStatusException reissue = assertThrows(ResponseStatusException.class, () -> auth.reissue("refresh"));
        assertEquals(HttpStatus.FORBIDDEN, reissue.getStatusCode());
        assertEquals(login.getReason(), reissue.getReason());
        verify(jwt, never()).createAccessToken(any());
        verify(jwt, never()).createRefreshToken(any());
    }

    @Test
    void 이미_연결된_채팅도_정지_중에는_전송할_수_없다() {
        suspend();
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> chat.send(1L, 2L, "안녕"));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(messages);
    }
}
