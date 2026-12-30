package com.example.backend.service;

import com.example.backend.model.entity.*;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PostCancellationRequestServiceTest {

    @Mock
    private PostCancellationRequestRepository cancellationRepository;

    @Mock
    private PostRepository postRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private ChatRoomRepository chatRoomRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private ChatRoomService chatRoomService;

    @InjectMocks
    private PostCancellationRequestService cancellationService;

    private static final Long POST_ID = 10L;
    private static final Long HOST_ID = 1L;
    private static final Long ADMIN_ID = 2L;
    private static final Long PARTICIPANT_ID = 3L;
    private static final Long REQUEST_ID = 20L;

    private Post post;
    private Member host;
    private Member admin;
    private Member participant;
    private PostCancellationRequest request;
    private Participation participation;

    @BeforeEach
    void setUp() {

        host = createMember(HOST_ID);
        admin = createMember(ADMIN_ID);
        participant = createMember(PARTICIPANT_ID);

        ReflectionTestUtils.setField(admin, "role", MemberRole.ADMIN);

        post = new Post(
                host,
                MatchType.MEETING,
                "취소 테스트 모임",
                "테스트 내용",
                null,
                "서울",
                null,
                LocalDateTime.now().plusDays(1),
                (byte) 2,
                (byte) 2,
                10000
        );

        ReflectionTestUtils.setField(post, "id", POST_ID);

        post.closePost();

        request = new PostCancellationRequest(
                post, host, "개인 사정으로 취소 신청"
        );

        ReflectionTestUtils.setField(request, "id", REQUEST_ID);

        participation = Participation.builder()
                .id(100L)
                .post(post)
                .member(participant)
                .status(ParticipationStatus.ACCEPTED)
                .build();
    }

    private Member createMember(Long id) {

        Member member = Member.create(
                id + "@test.com",
                "password",
                "테스트회원",
                "회원" + id,
                "MALE",
                LocalDate.of(2000, 1, 1),
                String.format("0100000%04d", id)
        );

        ReflectionTestUtils.setField(member, "id", id);

        return member;
    }

    private void stubRequest() {

        when(postRepository.findByIdForUpdate(POST_ID))
                .thenReturn(Optional.of(post));

        when(memberRepository.findById(HOST_ID))
                .thenReturn(Optional.of(host));

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);
    }

    private void stubReview() {

        when(memberRepository.findById(ADMIN_ID))
                .thenReturn(Optional.of(admin));

        when(cancellationRepository.findPostIdById(REQUEST_ID))
                .thenReturn(Optional.of(POST_ID));

        when(postRepository.findByIdForUpdate(POST_ID))
                .thenReturn(Optional.of(post));

        when(cancellationRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(request));
    }

    private void stubApproval() {

        stubReview();

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);

        when(participationRepository.findAllForCancellation(POST_ID))
                .thenReturn(List.of(participation));
    }

    // 취소 신청 정상 등록
    @Test
    void 취소_신청하면_검토_대기_상태가_된다() {

        stubRequest();

        when(cancellationRepository.save(any(PostCancellationRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var result = cancellationService.requestCancellation(
                POST_ID, HOST_ID, "개인 사정"
        );

        assertEquals(PostCancellationStatus.PENDING, result.status());
        assertEquals(PostStatus.CLOSED, post.getStatus());
    }

    // 중복 취소 신청 방지
    @Test
    void 검토_대기_중인_신청이_있으면_중복_신청할_수_없다() {

        stubRequest();

        when(cancellationRepository.existsByPost_IdAndStatus(
                POST_ID, PostCancellationStatus.PENDING))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> cancellationService.requestCancellation(
                        POST_ID, HOST_ID, "중복 신청"
                )
        );

        assertEquals(409, exception.getStatusCode().value());

        verify(cancellationRepository, never())
                .save(any(PostCancellationRequest.class));
    }

    // 유료 모임 취소 승인 및 참여 상태 변경
    @Test
    void 관리자_승인시_유료_모임도_취소할_수_있다() {

        stubApproval();

        when(paymentRepository.existsByParticipationIdInAndStatusIn(
                List.of(100L),
                List.of(PaymentStatus.SETTLED)
        )).thenReturn(false);

        var result = cancellationService.approve(
                REQUEST_ID, ADMIN_ID
        );

        assertEquals(PostCancellationStatus.APPROVED, result.status());
        assertEquals(PostStatus.CANCELLED, post.getStatus());
        assertEquals(ParticipationStatus.CANCELLED, participation.getStatus());

        verify(chatRoomService)
                .notifyConfirmedCancellation(post, admin);

        verify(notificationService)
                .notifyPostCancellation(
                        participant,
                        admin,
                        post,
                        "관리자 승인으로 모임이 취소되었습니다."
                );
    }

    // 정산 완료 모임 취소 제한
    @Test
    void 이미_정산된_결제가_있으면_취소할_수_없다() {

        stubApproval();

        when(paymentRepository.existsByParticipationIdInAndStatusIn(
                List.of(100L),
                List.of(PaymentStatus.SETTLED)
        )).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> cancellationService.approve(
                        REQUEST_ID, ADMIN_ID
                )
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertEquals(PostCancellationStatus.PENDING, request.getStatus());
        assertEquals(ParticipationStatus.ACCEPTED, participation.getStatus());

        verifyNoInteractions(chatRoomService, notificationService);
    }

    // 관리자 거절 시 기존 모임 유지
    @Test
    void 관리자_거절시_기존_모임을_유지한다() {

        stubReview();

        var result = cancellationService.reject(
                REQUEST_ID,
                ADMIN_ID,
                "취소 사유가 적절하지 않습니다."
        );

        assertEquals(PostCancellationStatus.REJECTED, result.status());
        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertEquals(ParticipationStatus.ACCEPTED, participation.getStatus());

        assertEquals(
                "취소 사유가 적절하지 않습니다.",
                result.reviewReason()
        );

        verifyNoInteractions(chatRoomService);
    }

    // 일반 회원의 관리자 승인 API 접근 차단에 필요한 서비스 권한 검증
    @Test
    void 일반_회원은_취소_승인할_수_없다() {

        when(memberRepository.findById(HOST_ID))
                .thenReturn(Optional.of(host));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> cancellationService.approve(
                        REQUEST_ID, HOST_ID
                )
        );

        assertEquals(403, exception.getStatusCode().value());

        verifyNoInteractions(cancellationRepository);
    }

    // 중복 승인 방지
    @Test
    void 이미_처리된_취소_신청은_다시_승인할_수_없다() {

        stubReview();

        request.approve(admin);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> cancellationService.approve(
                        REQUEST_ID, ADMIN_ID
                )
        );

        assertEquals(409, exception.getStatusCode().value());

        verifyNoInteractions(participationRepository, chatRoomService);
    }

    @Test
    void 취소_사유가_비어_있으면_400을_반환한다() {
        stubRequest();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> cancellationService.requestCancellation(POST_ID, HOST_ID, " "));

        assertEquals(400, e.getStatusCode().value());
        verify(cancellationRepository, never()).save(any());
    }
}