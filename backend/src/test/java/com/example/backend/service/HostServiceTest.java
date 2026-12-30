package com.example.backend.service;

import com.example.backend.model.dto.host.HostReviewDto;
import com.example.backend.model.entity.HostApplication;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.HostApplicationStatus;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;
import com.example.backend.model.repository.HostRatingRepository;
import com.example.backend.model.repository.HostRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.model.repository.VerificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HostServiceTest {

    private static final Long APPLICATION_ID = 10L;
    private static final Long APPLICANT_ID = 1L;
    private static final Long ADMIN_ID = 2L;

    @Mock
    private HostRepository hostRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private PostRepository postRepository;
    @Mock
    private HostRatingRepository hostRatingRepository;
    @Mock
    private ParticipationRepository participationRepository;
    @Mock
    private VerificationService verificationService;
    @Mock
    private VerificationRepository verificationRepository;
    @InjectMocks
    private HostService hostService;

    private static Member member(Long id) {
        Member member = Member.create(id + "@test.com", "pw", "회원" + id, "회원" + id, "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-000" + id);
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static HostApplication application(HostApplicationStatus status) {
        return HostApplication.builder().id(APPLICATION_ID).member(member(APPLICANT_ID))
                .introduction("소개").status(status).build();
    }

    private static void assertStatus(HttpStatus expected, Runnable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }

    /** 대기 중인 신청과 이를 검토할 관리자를 준비한다. */
    private HostApplication givenPending() {
        HostApplication application = application(HostApplicationStatus.PENDING);
        Member admin = member(ADMIN_ID);
        admin.updateRole(MemberRole.ADMIN);
        when(hostRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));
        when(memberRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        return application;
    }

    private void givenVerified(Long memberId, VerifyType... types) {
        when(verificationRepository.findByMember_IdInAndVerifyTypeInAndStatus(any(), any(), eq(VerificationStatus.VERIFIED)))
                .thenReturn(Stream.of(types)
                        .map(type -> Verification.builder().member(member(memberId)).verifyType(type).build())
                        .toList());
    }

    @Test
    void 승인하면_검토_정보를_기록하고_권한은_결제_전까지_유지한다() {
        HostApplication application = givenPending();
        givenVerified(APPLICANT_ID, VerifyType.PHONE, VerifyType.REGION);

        hostService.approve(APPLICATION_ID, ADMIN_ID);

        assertEquals(HostApplicationStatus.APPROVED, application.getStatus());
        assertEquals(ADMIN_ID, application.getReviewer().getId());
        assertNotNull(application.getReviewedAt());
        assertEquals(MemberRole.USER, application.getMember().getRole());
        verify(memberRepository, never()).grantHost(any());
        verify(notificationService).notifyHostResult(application);
    }

    @Test
    void 거절하면_사유와_검토_정보를_기록한다() {
        HostApplication application = givenPending();

        hostService.reject(APPLICATION_ID, ADMIN_ID, "소개글 부족");

        assertEquals(HostApplicationStatus.REJECTED, application.getStatus());
        assertEquals("소개글 부족", application.getRejectReason());
        assertEquals(ADMIN_ID, application.getReviewer().getId());
        assertNotNull(application.getReviewedAt());
        verify(notificationService).notifyHostResult(application);
    }

    @Test
    void 거절_사유가_없거나_300자를_넘으면_400() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, null));
        assertStatus(HttpStatus.BAD_REQUEST, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, " "));
        assertStatus(HttpStatus.BAD_REQUEST, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, "a".repeat(301)));
        verifyNoInteractions(hostRepository, notificationService);
    }

    @Test
    void 이미_처리된_신청이면_409() {
        when(hostRepository.findById(APPLICATION_ID))
                .thenReturn(Optional.of(application(HostApplicationStatus.APPROVED)));

        assertStatus(HttpStatus.CONFLICT, () -> hostService.approve(APPLICATION_ID, ADMIN_ID));
        assertStatus(HttpStatus.CONFLICT, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, "사유"));
        verifyNoInteractions(notificationService);
    }

    @Test
    void 없는_신청이면_404() {
        when(hostRepository.findById(APPLICATION_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> hostService.approve(APPLICATION_ID, ADMIN_ID));
        assertStatus(HttpStatus.NOT_FOUND, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, "사유"));
        assertStatus(HttpStatus.NOT_FOUND, () -> hostService.findById(APPLICATION_ID));
    }

    @Test
    void 검토자가_DB에서_활성_관리자가_아니면_403이고_신청은_그대로다() {
        Member host = member(ADMIN_ID);
        host.updateRole(MemberRole.HOST);
        Member withdrawnAdmin = member(ADMIN_ID);
        withdrawnAdmin.updateRole(MemberRole.ADMIN);
        withdrawnAdmin.withdraw();

        HostApplication application = application(HostApplicationStatus.PENDING);
        when(hostRepository.findById(APPLICATION_ID)).thenReturn(Optional.of(application));

        for (Optional<Member> reviewer : List.of(Optional.of(member(ADMIN_ID)), Optional.of(host),
                Optional.of(withdrawnAdmin), Optional.<Member>empty())) {
            when(memberRepository.findById(ADMIN_ID)).thenReturn(reviewer);

            assertStatus(HttpStatus.FORBIDDEN, () -> hostService.approve(APPLICATION_ID, ADMIN_ID));
            assertStatus(HttpStatus.FORBIDDEN, () -> hostService.reject(APPLICATION_ID, ADMIN_ID, "사유"));
        }

        assertEquals(HostApplicationStatus.PENDING, application.getStatus());
        assertNull(application.getReviewer());
        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @CsvSource({"PHONE,동네 인증을", "REGION,휴대폰 인증을", ",휴대폰 인증과 동네 인증을"})
    void 인증을_모두_마치지_않은_신청은_승인할_수_없다(VerifyType verified, String missing) {
        HostApplication application = givenPending();
        givenVerified(APPLICANT_ID, verified == null ? new VerifyType[0] : new VerifyType[]{verified});

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> hostService.approve(APPLICATION_ID, ADMIN_ID));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals("신청자가 " + missing + " 마쳐야 승인할 수 있습니다.", e.getReason());
        assertEquals(HostApplicationStatus.PENDING, application.getStatus());
        assertNull(application.getReviewer());
        verifyNoInteractions(notificationService);
    }

    @Test
    void 목록에서_회원별_인증_결과를_구분한다() {
        HostApplication other = HostApplication.builder().id(11L).member(member(3L))
                .status(HostApplicationStatus.PENDING).build();
        when(hostRepository.findAll(PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(application(HostApplicationStatus.PENDING), other)));
        givenVerified(APPLICANT_ID, VerifyType.PHONE);

        List<HostReviewDto> result = hostService.findAll(0, 10).getContent();

        assertTrue(result.get(0).phoneVerified());
        assertFalse(result.get(0).regionVerified());
        assertFalse(result.get(1).phoneVerified());
        assertFalse(result.get(1).regionVerified());
    }
}
