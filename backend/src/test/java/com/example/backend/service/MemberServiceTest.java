package com.example.backend.service;

import com.example.backend.model.dto.member.MemberEditDto;
import com.example.backend.model.entity.Member;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.security.TokenManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    private static final Long MEMBER_ID = 1L;

    @Mock
    private ParticipationService participationService;
    @Mock
    private ChatRoomService chatRoomService;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenManager tokenManager;
    @Mock
    private ProfileImageService profileImageService;
    @Mock
    private PostService postService;
    @Mock
    private PostLikeService postLikeService;
    @Mock
    private PhotoVerificationService photoVerificationService;
    @InjectMocks
    private MemberService memberService;

    private final Member member = Member.create("a@test.com", "encoded", "회원", "회원", "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-0000");

    private void givenMember() {
        when(memberRepository.findWithLockById(MEMBER_ID)).thenReturn(Optional.of(member));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "wrong"})
    void 현재_비밀번호가_없거나_틀리면_닉네임을_변경하지_않는다(String password) {
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));
        MemberEditDto request = new MemberEditDto(password, null, "새닉네임");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> memberService.update(request, MEMBER_ID));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("회원", member.getNickname());
        verifyNoInteractions(tokenManager);
    }

    @Test
    void 현재_비밀번호가_맞으면_닉네임만_변경할_수_있다() {
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(member));
        when(passwordEncoder.matches("correct", "encoded")).thenReturn(true);

        memberService.update(new MemberEditDto("correct", null, "새닉네임"), MEMBER_ID);

        assertEquals("새닉네임", member.getNickname());
        assertEquals("encoded", member.getPassword());
    }

    @Test
    void 탈퇴하면_회원의_모든_토큰을_차단한다() {
        givenMember();
        when(passwordEncoder.matches("pw", "encoded")).thenReturn(true);

        memberService.delete("pw", MEMBER_ID, "token");

        assertEquals(MemberStatus.DELETED, member.getStatus());
        verify(tokenManager).blacklistAccessToken("token");
        verify(tokenManager).deleteRefreshToken(MEMBER_ID);
        verify(tokenManager).blockMember(MEMBER_ID);
        verify(profileImageService).deleteAllByMember(MEMBER_ID);
        verify(postLikeService).deleteAllByMember(MEMBER_ID);
        verify(photoVerificationService).deleteByMember(MEMBER_ID);
    }

    @Test
    void 비밀번호가_틀리면_탈퇴도_차단도_하지_않는다() {
        givenMember();
        when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);

        assertThrows(ResponseStatusException.class, () -> memberService.delete("wrong", MEMBER_ID, "token"));

        assertEquals(MemberStatus.ACTIVE, member.getStatus());
        verifyNoInteractions(tokenManager);
    }

    @Test
    void 확정_모임으로_탈퇴가_거절되면_회원_정보를_유지한다() {

        givenMember();

        when(passwordEncoder.matches("pw", "encoded"))
                .thenReturn(true);

        doThrow(new ResponseStatusException(
                HttpStatus.CONFLICT, "진행 예정인 확정 모임이 있습니다."
        )).when(postService).deleteAllByMember(MEMBER_ID);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> memberService.delete("pw", MEMBER_ID, "token"));

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(MemberStatus.ACTIVE, member.getStatus());

        verifyNoInteractions(participationService, chatRoomService, profileImageService,
                tokenManager, postLikeService);
    }
}
