package com.example.backend.service;

import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Participation;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.NotificationType;
import com.example.backend.model.enums.ParticipationStatus;
import com.example.backend.model.enums.PostStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.MemberTagRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.model.dto.participation.ParticipationRequestDto;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceImplTest {

    private static final Long POST_ID = 10L;
    private static final Long HOST = 1L;
    private static final Long TARGET = 2L; // 차단당한 회원

    @Mock
    private ParticipationRepository participationRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MemberTagRepository memberTagRepository;
    @Mock
    private ProfileService profileService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BlockService blockService;
    @Mock
    private ChatRoomService chatRoomService;
    @InjectMocks
    private ParticipationServiceImpl participationService;

    private Post post;

    private static Member member(Long id) {
        Member member = Member.create(id + "@test.com", "pw", "회원" + id, "회원" + id, "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-000" + id);
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    // 회원 번호의 100배를 신청 번호로 쓰는 신청을 만든다.
    private Participation participation(Long memberId, ParticipationStatus status) {
        return Participation.builder()
                .id(memberId * 100).post(post).member(member(memberId)).status(status).build();
    }

    @BeforeEach
    void setUp() {
        post = new Post(member(HOST), MatchType.MEETING, "3:3 미팅", "내용", null, "서울", null,
                LocalDateTime.now().plusDays(1), (byte) 3, (byte) 3, 0);
        ReflectionTestUtils.setField(post, "id", POST_ID);
    }

    private void stubAccept(Participation target) {
        when(postRepository.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(participationRepository.findById(target.getId())).thenReturn(Optional.of(target));
    }

    @Test
    void 모집이_취소되면_대기_수락_참여자에게_거절이_아닌_취소를_알린다() {
        Participation applied = participation(3L, ParticipationStatus.APPLIED);
        Participation accepted = participation(4L, ParticipationStatus.ACCEPTED);
        Participation cancelled = participation(5L, ParticipationStatus.CANCELLED);
        Participation rejected = participation(6L, ParticipationStatus.REJECTED);
        when(participationRepository.findAllForCancellation(POST_ID))
                .thenReturn(List.of(applied, accepted, cancelled, rejected));

        participationService.rejectAllByPost(POST_ID);

        assertEquals(ParticipationStatus.REJECTED, applied.getStatus());
        assertEquals(ParticipationStatus.REJECTED, accepted.getStatus());
        verify(notificationService).notifyParticipate(applied, NotificationType.POST_CANCELLED);
        verify(notificationService).notifyParticipate(accepted, NotificationType.POST_CANCELLED);
        verifyNoMoreInteractions(notificationService);
    }

    @Test
    void 확정되면_그_회원을_차단한_대기_수락_신청자에게만_알린다() {
        Participation target = participation(TARGET, ParticipationStatus.APPLIED);
        Participation applied = participation(3L, ParticipationStatus.APPLIED);
        Participation accepted = participation(4L, ParticipationStatus.ACCEPTED);
        Participation cancelled = participation(5L, ParticipationStatus.CANCELLED);
        Participation rejected = participation(6L, ParticipationStatus.REJECTED);
        Participation notBlocker = participation(7L, ParticipationStatus.APPLIED);
        stubAccept(target);
        when(blockService.findBlockerIds(TARGET)).thenReturn(Set.of(3L, 4L, 5L, 6L));
        when(participationRepository.findByPost_IdAndHostFalseOrderByCreatedAtAsc(POST_ID))
                .thenReturn(List.of(target, applied, accepted, cancelled, rejected, notBlocker));

        participationService.accept(POST_ID, target.getId(), HOST);

        assertEquals(ParticipationStatus.ACCEPTED, target.getStatus());
        verify(notificationService).notifyParticipate(
                applied.getMember(), target.getMember(), post, NotificationType.BLOCK);
        verify(notificationService).notifyParticipate(
                accepted.getMember(), target.getMember(), post, NotificationType.BLOCK);
        verify(notificationService, times(2)).notifyParticipate(
                any(Member.class), any(Member.class), any(Post.class), eq(NotificationType.BLOCK));
    }

    @Test
    void 확정된_회원을_차단한_사람이_없으면_알리지_않는다() {
        Participation target = participation(TARGET, ParticipationStatus.APPLIED);
        stubAccept(target);
        when(blockService.findBlockerIds(TARGET)).thenReturn(Set.of());

        participationService.accept(POST_ID, target.getId(), HOST);

        verify(notificationService, never()).notifyParticipate(
                any(Member.class), any(Member.class), any(Post.class), eq(NotificationType.BLOCK));
    }

    @Test
    void 차단한_회원이_확정된_모집인지_확인한다() {
        when(participationRepository.findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(
                POST_ID, ParticipationStatus.ACCEPTED))
                .thenReturn(List.of(participation(TARGET, ParticipationStatus.ACCEPTED)));
        when(blockService.findBlockedByMeIds(3L)).thenReturn(Set.of(TARGET));
        when(blockService.findBlockedByMeIds(4L)).thenReturn(Set.of(9L));

        assertTrue(participationService.hasBlockedAccepted(POST_ID, 3L));
        assertFalse(participationService.hasBlockedAccepted(POST_ID, 4L));
    }

    private void blindDate() {
        Member host = member(HOST);
        ReflectionTestUtils.setField(host, "gender", "MALE");   // 작성자도 성별 정원 한 자리를 차지한다
        post = new Post(host, MatchType.BLIND_DATE, "소개팅", "내용", null, "서울", null,
                LocalDateTime.now().plusDays(1), (byte) 1, (byte) 1, 0);
        ReflectionTestUtils.setField(post, "id", POST_ID);
    }

    @Test
    void 소개팅은_수락하면_마감하고_대화방을_만든다() {
        blindDate();
        Participation target = participation(TARGET, ParticipationStatus.APPLIED);
        stubAccept(target);

        participationService.accept(POST_ID, target.getId(), HOST);

        assertEquals(PostStatus.CLOSED, post.getStatus());
        verify(chatRoomService).create(POST_ID);
    }

    @Test
    void 미팅은_수락해도_대화방을_만들지_않는다() {
        Participation target = participation(TARGET, ParticipationStatus.APPLIED);
        stubAccept(target);

        participationService.accept(POST_ID, target.getId(), HOST);

        assertEquals(PostStatus.RECRUITING, post.getStatus());
        verify(chatRoomService, never()).create(any());
    }

    @Test
    void 수락된_소개팅은_되돌리거나_취소할_수_없다() {
        blindDate();
        Participation target = participation(TARGET, ParticipationStatus.ACCEPTED);
        when(postRepository.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post));
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(participationRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(participationRepository.findByPost_IdAndMember_Id(POST_ID, TARGET)).thenReturn(Optional.of(target));

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> participationService.reset(POST_ID, target.getId(), HOST)).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> participationService.cancel(POST_ID, TARGET)).getStatusCode().value());
        assertEquals(ParticipationStatus.ACCEPTED, target.getStatus());
    }

    @Test
    void 모임_시간이_지난_게시글에는_신청할_수_없다() {
        ReflectionTestUtils.setField(
                post, "meetAt", LocalDateTime.now().minusMinutes(1)
        );

        when(postRepository.findByIdForUpdate(POST_ID))
                .thenReturn(Optional.of(post));

        when(memberRepository.findById(TARGET))
                .thenReturn(Optional.of(member(TARGET)));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> participationService.apply(
                        POST_ID,
                        TARGET,
                        new ParticipationRequestDto("신청")
                )
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(
                "모임 시간이 지나 신청할 수 없습니다.",
                exception.getReason()
        );

        verifyNoInteractions(participationRepository);
    }

    @Test
    void 모임_시간이_지난_게시글은_결제를_준비할_수_없다() {
        ReflectionTestUtils.setField(post, "fee", 10000);
        ReflectionTestUtils.setField(
                post, "meetAt", LocalDateTime.now().minusMinutes(1)
        );

        when(postRepository.findByIdForUpdate(POST_ID))
                .thenReturn(Optional.of(post));

        when(memberRepository.findById(TARGET))
                .thenReturn(Optional.of(member(TARGET)));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> participationService.preparePaid(
                        POST_ID, TARGET, "신청"
                )
        );

        assertEquals(409, exception.getStatusCode().value());

        assertEquals(
                "모임 시간이 지나 신청할 수 없습니다.",
                exception.getReason()
        );

        verifyNoInteractions(participationRepository);
    }

    @Test
    void 결제_대기_중에도_모임_시간이_지나면_결제할_수_없다() {
        ReflectionTestUtils.setField(post, "fee", 10000);
        ReflectionTestUtils.setField(
                post, "meetAt", LocalDateTime.now().minusMinutes(1)
        );

        Participation target = participation(
                TARGET,
                ParticipationStatus.PAYMENT_PENDING
        );

        when(participationRepository.findWithLockById(target.getId()))
                .thenReturn(Optional.of(target));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> participationService.validatePayable(
                        target.getId(), TARGET
                )
        );

        assertEquals(409, exception.getStatusCode().value());

        assertEquals(
                "모임 시간이 지나 신청할 수 없습니다.",
                exception.getReason()
        );

        assertEquals(
                ParticipationStatus.PAYMENT_PENDING,
                target.getStatus()
        );
    }

    @Test
    void 모임_시간이_지나면_마감_후_1시간_안이어도_취소할_수_없다() {
        post.closePost();
        ReflectionTestUtils.setField(post, "meetAt", LocalDateTime.now().minusMinutes(1));
        Participation target = participation(TARGET, ParticipationStatus.ACCEPTED);
        when(postRepository.findByIdForUpdate(POST_ID)).thenReturn(Optional.of(post));
        when(participationRepository.findByPost_IdAndMember_Id(POST_ID, TARGET)).thenReturn(Optional.of(target));

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> participationService.cancel(POST_ID, TARGET)).getStatusCode().value());
        assertEquals(ParticipationStatus.ACCEPTED, target.getStatus());
    }

    @Test
    void 탈퇴해도_이미_진행된_확정_모임의_수락은_유지한다() {
        post.closePost();
        ReflectionTestUtils.setField(post, "meetAt", LocalDateTime.now().minusMinutes(1));
        Participation target = participation(TARGET, ParticipationStatus.ACCEPTED);
        when(participationRepository.findByMember_IdAndStatusIn(eq(TARGET), any())).thenReturn(List.of(target));

        participationService.cancelAllByMember(TARGET);

        assertEquals(ParticipationStatus.ACCEPTED, target.getStatus());
    }


}
