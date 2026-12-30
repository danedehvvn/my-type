package com.example.backend.service;

import com.example.backend.exception.DuplicateMemberException;
import com.example.backend.exception.InvalidSignupException;
import com.example.backend.model.dto.member.MemberSignupDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.repository.MemberAgreementRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.security.JwtProvider;
import com.example.backend.security.TokenManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String PHONE = "01012345678";

    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MemberAgreementRepository memberAgreementRepository;
    @Mock
    private JwtProvider jwtProvider;
    @Mock
    private TokenManager tokenManager;
    @Mock
    private ProfileService profileService;
    @Mock
    private ProfileImageService profileImageService;
    @Mock
    private MultipartFile profileImage;
    @InjectMocks
    private AuthService authService;

    private static MemberSignupDto signup(String phone) {
        return new MemberSignupDto("a@test.com", "pw123456", "홍길동", "닉네임", "FEMALE",
                LocalDate.now().minusYears(25), phone, true, null, List.of(), List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {PHONE, "010-1234-5678", "+82 10-1234-5678", "+82 010-1234-5678"})
    void 어떤_형식으로_가입해도_숫자만_저장한다(String phone) {
        authService.signup(signup(phone), List.of(profileImage));

        ArgumentCaptor<Member> saved = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).save(saved.capture());
        assertEquals(PHONE, saved.getValue().getPhone());
    }

    @Test
    void 형식만_다른_같은_번호는_중복이다() {
        when(memberRepository.existsByPhone(PHONE)).thenReturn(true);

        assertThrows(DuplicateMemberException.class, () -> authService.isExistsPhone("010-1234-5678"));
        assertThrows(DuplicateMemberException.class, () -> authService.signup(signup("010-1234-5678"), List.of(profileImage)));
        verify(memberRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "abc", "1234", "010123456789"})
    void 전화번호_형식이_틀리면_가입할_수_없다(String phone) {
        assertThrows(InvalidSignupException.class, () -> authService.signup(signup(phone), List.of(profileImage)));
        verify(memberRepository, never()).save(any());
    }
}
