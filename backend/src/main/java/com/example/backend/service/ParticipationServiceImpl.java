package com.example.backend.service;

import com.example.backend.model.dto.participation.ApplicantProfileDto;
import com.example.backend.model.dto.participation.ParticipationRequestDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.profile.ProfileResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Participation;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.MemberTagRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.repository.PostRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ParticipationServiceImpl implements ParticipationService {

    private static final int DECISION_HOURS = 1;
    private final ParticipationRepository participationRepository;
    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final MemberTagRepository memberTagRepository;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final BlockService blockService;
    private final ChatRoomService chatRoomService;
    private static final int FREE_MONTHLY_LIMIT = 1;
    private static final List<ParticipationStatus> LIVE_STATUSES =
            List.of(ParticipationStatus.APPLIED, ParticipationStatus.ACCEPTED);
    private final SubscriptionService subscriptionService;

    @Autowired
    public ParticipationServiceImpl(ParticipationRepository participationRepository,
                                    PostRepository postRepository,
                                    MemberRepository memberRepository,
                                    MemberTagRepository memberTagRepository,
                                    ProfileService profileService,
                                    NotificationService notificationService,
                                    BlockService blockService, ChatRoomService chatRoomService,
                                    SubscriptionService subscriptionService) {
        this.participationRepository = participationRepository;
        this.postRepository = postRepository;
        this.memberRepository = memberRepository;
        this.memberTagRepository = memberTagRepository;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.blockService = blockService;
        this.chatRoomService = chatRoomService;
        this.subscriptionService = subscriptionService;
    }

    @Override
    @Transactional
    public ParticipationResponseDto apply(Long postId, Long memberId, ParticipationRequestDto request) {
        // 같은 사람이 동시에 두 번 신청해도 한 번씩 처리되도록 게시글을 먼저 잠근다
        Post post = findPostForUpdate(postId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));

        validateApplicable(post, memberId);
        validateMembershipLimit(post, memberId);
        if (post.getFee() > 0) {    // 참가비가 없는 미팅은 결제 없이 신청 가능
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "결제 후 참여 가능한 미팅입니다.");
        }

        // 신청한 적이 없으면 새로 만든다 (상태 기본값은 APPLIED)
        Participation participation = participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .orElse(null);
        if (participation == null) {
            participation = Participation.builder()
                    .post(post)
                    .member(member)
                    .message(request.message())
                    .build();
            participationRepository.save(participation);

            notificationService.notifyParticipate(post.getMember(), member, post, NotificationType.APPLY);
            return ParticipationResponseDto.from(participation);
        }

        // 한 게시글에 한 사람은 한 줄만 저장 가능 (UNIQUE), 취소했던 신청은 다시 대기로 바꾼다
        if (participation.getStatus() != ParticipationStatus.CANCELLED && participation.getStatus() != ParticipationStatus.PAYMENT_PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 신청한 게시글입니다.");
        }
        participation.setStatus(ParticipationStatus.APPLIED);
        participation.setMessage(request.message());
        participation.setDecidedAt(null);

        notificationService.notifyParticipate(post.getMember(), member, post, NotificationType.APPLY);
        return ParticipationResponseDto.from(participation);
    }

    @Override
    @Transactional
    public Participation preparePaid(Long postId, Long memberId, String message) {
        Post post = findPostForUpdate(postId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));

        validateApplicable(post, memberId);
        validateMembershipLimit(post, memberId);
        if (post.getFee() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "참가비가 없는 미팅은 결제 없이 바로 신청 가능");
        }

        Participation participation = participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .orElse(null);
        if (participation == null) { // 처음신청 시 결제 대기 상태
            participation = Participation.builder()
                    .post(post)
                    .member(member)
                    .message(message)
                    .status(ParticipationStatus.PAYMENT_PENDING)
                    .build();
            return participationRepository.save(participation);
        }

        // 한 게시글에 한 신청자
        if (participation.getStatus() != ParticipationStatus.CANCELLED
                && participation.getStatus() != ParticipationStatus.PAYMENT_PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 신청한 게시글입니다.");
        }
        participation.setStatus(ParticipationStatus.PAYMENT_PENDING);
        participation.setMessage(message);
        participation.setDecidedAt(null);
        return participation;
    }

    @Override
    public List<ParticipationResponseDto> findApplicants(Long postId, Long memberId, ParticipationStatus status) {
        Post post = findPost(postId);
        checkHost(post, memberId);

        List<Participation> participations;
        if (status == null) {
            participations = participationRepository
                    .findByPost_IdAndHostFalseOrderByCreatedAtAsc(postId);
        } else {
            participations = participationRepository
                    .findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(postId, status);
        }
        return participations.stream()
                .filter(p -> p.getStatus() != ParticipationStatus.PAYMENT_PENDING)
                .map(ParticipationResponseDto::from)
                .toList();
    }

    @Override
    public ParticipationResponseDto findMine(Long postId, Long memberId) {
        Participation participation = participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "신청이 존재하지 않습니다."));
        return ParticipationResponseDto.from(participation);
    }

    // 내가 차단한 회원이 이 게시글에 참여 확정되어 있는지 확인한다. 대기 중인 회원은 세지 않는다.
    @Override
    public boolean hasBlockedAccepted(Long postId, Long memberId) {
        Set<Long> blockedIds = blockService.findBlockedByMeIds(memberId);
        return participationRepository
                .findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(postId, ParticipationStatus.ACCEPTED).stream()
                .anyMatch(participation -> blockedIds.contains(participation.getMember().getId()));
    }

    @Override
    public List<ParticipationResponseDto> findAllMine(Long memberId) {
        return
                participationRepository.findByMember_IdAndHostFalseOrderByCreatedAtDesc(memberId).stream()
                        .filter(p -> p.getStatus() != ParticipationStatus.PAYMENT_PENDING)
                        .map(ParticipationResponseDto::from)
                        .toList();
    }

    @Override
    public List<ApplicantProfileDto> findApplicantProfiles(Long postId, Long memberId) {
        Post post = findPost(postId);
        checkHost(post, memberId);

        // 탈퇴 회원도 막히지 않도록 memberService 대신 신청에 붙은 회원을 바로 쓴다
        List<Member> members = participationRepository
                .findByPost_IdAndHostFalseOrderByCreatedAtAsc(postId).stream()
                .filter(p -> p.getStatus() != ParticipationStatus.PAYMENT_PENDING)
                .map(Participation::getMember)
                .toList();

        // 관심사를 한 번에 가져와서 회원별로 묶는다
        List<Long> memberIds = members.stream().map(Member::getId).toList();
        Map<Long, List<String>> interests = memberTagRepository
                .findByMember_IdInAndTag_TagType(memberIds, TagType.INTEREST).stream()
                .collect(Collectors.groupingBy(
                        memberTag -> memberTag.getMember().getId(),
                        Collectors.mapping(memberTag ->
                                memberTag.getTag().getName(), Collectors.toList())));

        return members.stream()
                .map(member -> ApplicantProfileDto.from(member,
                        interests.getOrDefault(member.getId(), List.of())))
                .toList();
    }

    // 글을 쓴 주선자가 맞는지 확인 (수락 / 거절에서도 같이 쓴다)
    private void checkHost(Post post, Long memberId) {
        if (!post.getMember().getId().equals(memberId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "게시글을 쓴 주선자만 할 수 있습니다.");
        }
    }

    // 신청 가능한 게시글인지 확인
    private void validateApplicable(Post post, Long memberId) {
        if (post.getStatus() != PostStatus.RECRUITING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "모집 중인 게시글이 아닙니다.");
        }

        // 모임 시간이 지난 게시글에는 신청할 수 없다.
        if (!post.getMeetAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"모임 시간이 지나 신청할 수 없습니다.");
        }

        if (post.getMember().getId().equals(memberId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"자신이 쓴 게시글에는 신청할 수 없습니다.");
        }

        blockService.validateNotBlocked(
                memberId, post.getMember().getId()
        );
    }

    // 미구독자 신청 제한
    private void validateMembershipLimit(Post post, Long memberId) {
        if (subscriptionService.hasMemberBenefits(memberId)) {                       // Basic/주선자 구독 중이면 제한 없음
            return;
        }
        if (post.getFee() > 0) {                                                     // 유료 모임은 구독 회원 전용
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "참가비가 있는 모임은 구독 회원만 신청할 수 있습니다.");
        }
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();  // 이번 달 1일 00:00 (서버 시간 = 한국 시간)
        long used = participationRepository.countByMember_IdAndHostFalseAndStatusInAndUpdatedAtGreaterThanEqual(
                memberId, LIVE_STATUSES, monthStart);                                 // 이번 달 살아 있는 신청 수(1개)
        if (used >= FREE_MONTHLY_LIMIT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "미구독 회원은 한 달에 1번만 신청할 수 있어요. Basic 구독 시 제한 없이 신청할 수 있어요.");
        }
    }

    @Override
    @Transactional
    public ParticipationResponseDto accept(Long postId, Long participationId, Long memberId) {

        // 수락이 동시에 들어와도 정원을 넘지 않도록 게시글을 먼저 잠근다 (다른 조회보다 먼저 해야 한다)
        Post post = findPostForUpdate(postId);

        Participation participation = findForHost(postId, participationId, memberId);
        checkDecidable(participation.getPost());
        checkApplied(participation);
        checkCapacity(participation);

        participation.setStatus(ParticipationStatus.ACCEPTED);
        participation.setDecidedAt(LocalDateTime.now());

        notificationService.notifyParticipate(participation.getMember().getId(), memberId, postId, NotificationType.ACCEPT);
        notifyBlockers(participation);

        // 소개팅일 경우 바로 마감 후 채팅방 생성
        if(post.getMatchType() == MatchType.BLIND_DATE) {
            if(post.getStatus() == PostStatus.RECRUITING) post.closePost();
            chatRoomService.create(postId);
        }

        return ParticipationResponseDto.from(participation);
    }

    // 확정된 회원을 차단한 다른 신청자(대기 / 수락)에게 참여 확정을 알린다.
    private void notifyBlockers(Participation accepted) {
        Post post = accepted.getPost();
        Set<Long> blockerIds = blockService.findBlockerIds(accepted.getMember().getId());
        if (blockerIds.isEmpty()) {
            return;
        }
        participationRepository.findByPost_IdAndHostFalseOrderByCreatedAtAsc(post.getId()).stream()
                .filter(other -> other.getStatus() == ParticipationStatus.APPLIED
                        || other.getStatus() == ParticipationStatus.ACCEPTED)
                .map(Participation::getMember)
                .filter(member -> blockerIds.contains(member.getId()))
                .forEach(member -> notificationService.notifyParticipate(
                        member, accepted.getMember(), post, NotificationType.BLOCK));
    }

    @Override
    @Transactional
    public ParticipationResponseDto reject(Long postId, Long participationId, Long memberId) {

        findPostForUpdate(postId);
        Participation participation = findForHost(postId, participationId, memberId);
        checkDecidable(participation.getPost());
        checkApplied(participation);

        participation.setStatus(ParticipationStatus.REJECTED);
        participation.setDecidedAt(LocalDateTime.now());

        notificationService.notifyParticipate(participation.getMember().getId(), memberId, postId, NotificationType.REJECT);
        return ParticipationResponseDto.from(participation);
    }

    @Override
    @Transactional
    public ParticipationResponseDto reset(Long postId, Long participationId, Long memberId) {

        findPostForUpdate(postId);
        Participation participation = findForHost(postId, participationId, memberId);
        checkDecidable(participation.getPost());
        checkBlindDate(participation);

        if (participation.getStatus() != ParticipationStatus.ACCEPTED
                && participation.getStatus() != ParticipationStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "수락하거나 거절한 신청만 대기로 되돌릴 수 있습니다.");
        }

        participation.setStatus(ParticipationStatus.APPLIED);
        participation.setDecidedAt(null);
        notificationService.notifyParticipate(participation, NotificationType.RESET);
        return ParticipationResponseDto.from(participation);
    }

    @Override
    @Transactional
    public ParticipationResponseDto cancel(Long postId, Long memberId) {

        findPostForUpdate(postId);
        // 로그인한 회원의 신청만 찾으니까 남의 신청은 취소할 수 없다
        Participation participation = participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "신청이 존재하지 않습니다."));

        if (participation.isHost()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "주선자 본인은 변경할 수 없습니다.");
        }
        checkBlindDate(participation);

        // 마감 1시간 뒤에는 채팅방이 만들어지므로 그때부터는 취소할 수 없다
        checkDecidable(participation.getPost());

        // 거절된 신청을 취소하면 다시 신청할 수 있게 되므로 막는다
        if (participation.getStatus() != ParticipationStatus.APPLIED
                && participation.getStatus() != ParticipationStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "대기 중이거나 수락된 신청만 취소할 수 있습니다.");
        }

        participation.setStatus(ParticipationStatus.CANCELLED);
        notificationService.notifyParticipate(participation, NotificationType.CANCEL);
        return ParticipationResponseDto.from(participation);
    }

    // 주선자가 처리할 신청을 찾는다 (세 기능에서 같이 쓴다)
    private Participation findForHost(Long postId, Long participationId, Long memberId) {
        Participation participation = participationRepository.findById(participationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "신청이 존재하지 않습니다."));

        if (!participation.getPost().getId().equals(postId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이 게시글의 신청이 아닙니다.");
        }

        checkHost(findPost(postId), memberId);

        if (participation.isHost()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "주선자 본인은 변경할 수 없습니다.");
        }
        return participation;
    }

    // 대기 중인 신청만 수락 / 거절할 수 있다 (취소한 신청은 여기서 막힌다)
    private void checkApplied(Participation participation) {
        if (participation.getStatus() != ParticipationStatus.APPLIED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "대기 중인 신청이 아닙니다.");
        }
    }

    // 신청자와 같은 성별의 자리가 남았는지 확인
    private void checkCapacity(Participation participation) {
        Post post = participation.getPost();
        String gender = participation.getMember().getGender();

        int capacity = "MALE".equals(gender) ? post.getMaleCapacity() : post.getFemaleCapacity();

        long accepted = participationRepository.countByPost_IdAndHostFalseAndStatusAndMember_Gender(
                post.getId(), ParticipationStatus.ACCEPTED, gender);

        // 소개팅은 글쓴이도 참여하므로 글쓴이 자리 하나를 채운 것으로 센다
        if (post.getMatchType() == MatchType.BLIND_DATE && gender.equals(post.getMember().getGender())) {
            accepted++;
        }

        if (accepted >= capacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "모집 인원이 다 찼습니다.");
        }
    }

    // 모집 중이거나, 마감한 지 1시간이 안 된 글만 수락 / 거절 / 되돌리기 가능
    private void checkDecidable(Post post) {
        if (chatRoomService.hasChatRoom(post.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "채팅방이 생성된 모임의 참여 상태는 변경할 수 없습니다."
            );
        }

        // 모임 시간이 지나면 모집 상태와 관계없이 변경할 수 없다
        if (!post.getMeetAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "모임 시간이 지나 참여 상태를 변경할 수 없습니다.");
        }

        if (post.getStatus() == PostStatus.RECRUITING) {
            return;
        }
        if (post.getStatus() == PostStatus.CLOSED && post.getClosedAt() != null
                && LocalDateTime.now().isBefore(post.getClosedAt().plusHours(DECISION_HOURS))) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "취소됐거나 마감 후 1시간이 지난 게시글입니다.");
    }

    private void checkBlindDate(Participation participation) {
        if(participation.getPost().getMatchType() == MatchType.BLIND_DATE
        && participation.getStatus() == ParticipationStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "매칭이 확정된 소개팅은 변경할 수 없습니다.");
        }
    }

    @Override
    public List<Long> findExpiredPostIds() {
        return participationRepository.findExpiredPostIds(ParticipationStatus.APPLIED,
                PostStatus.CLOSED, LocalDateTime.now().minusHours(DECISION_HOURS));
    }

    @Override
    @Transactional
    public void rejectExpired(Long postId) {

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusHours(DECISION_HOURS);

        // 게시글 잠금
        Post post = postRepository.findByIdForUpdate(postId)
                .orElse(null);

        // 잠금을 얻은 이후에도 자동 거절 대상인지 재검증
        if (post == null
                || post.getStatus() != PostStatus.CLOSED
                || post.getClosedAt() == null
                || post.getClosedAt().isAfter(cutoff)) {
            return;
        }

        // 참여 내역을 최신 상태로 잠금 조회
        List<Participation> participations =
                participationRepository.findAllForCancellation(postId);

        for (Participation participation : participations) {

            if (participation.isHost()
                    || participation.getStatus() != ParticipationStatus.APPLIED) {
                continue;
            }

            participation.setStatus(ParticipationStatus.REJECTED);
            participation.setDecidedAt(now);

            notificationService.notifyParticipate(participation, NotificationType.REJECT);
        }
    }

    @Override
    public List<Long> findPostIdsForChatRoom() {
        return participationRepository.findPostIdsWithoutChatRoom(
                ParticipationStatus.ACCEPTED, PostStatus.CLOSED,
                LocalDateTime.now().minusHours(DECISION_HOURS));
    }

    @Override
    @Transactional
    public void cancelAllByMember(Long memberId) {
        List<Participation> participations = participationRepository.findByMember_IdAndStatusIn(
                memberId, List.of(ParticipationStatus.APPLIED, ParticipationStatus.ACCEPTED));

        for (Participation participation : participations) {
            // 이미 진행된 확정 모임의 수락 내역은 정산 대상이므로 남긴다
            Post post = participation.getPost();
            if (participation.getStatus() == ParticipationStatus.ACCEPTED
                    && post.getStatus() == PostStatus.CLOSED
                    && !post.getMeetAt().isAfter(LocalDateTime.now())) {
                continue;
            }

            participation.setStatus(ParticipationStatus.CANCELLED);
            notificationService.notifyParticipate(participation, NotificationType.CANCEL);
        }
    }

    @Override
    @Transactional
    public void rejectAllByPost(Long postId) {
        LocalDateTime now = LocalDateTime.now();

        // 결제 승인 중인 신청도 빠지지 않도록 잠금 후 최신 상태로 조회
        for (Participation participation :
                participationRepository.findAllForCancellation(postId)) {

            // 주선자 본인은 거절 대상이 아니다
            if (participation.isHost()) {
                continue;
            }

            if (participation.getStatus() == ParticipationStatus.APPLIED
                    || participation.getStatus() == ParticipationStatus.ACCEPTED) {
                participation.setStatus(ParticipationStatus.REJECTED);
                participation.setDecidedAt(now);

                notificationService.notifyParticipate(participation, NotificationType.POST_CANCELLED);
            }
        }
    }

    // 삭제된 게시글은 없는 글로 본다 (DB 에서 지우지 않고 deletedAt 만 채우기 때문)
    private Post findPost(Long postId) {
        return postRepository.findById(postId)
                .filter(post -> post.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "게시글이 존재하지 않습니다."));
    }

    // findPost 와 같지만 게시글을 잠근다 (트랜잭션이 끝날 때까지 다른 요청은 기다린다)
    private Post findPostForUpdate(Long postId) {
        return postRepository.findByIdForUpdate(postId)
                .filter(post -> post.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "게시글이 존재하지 않습니다."));
    }

    @Override
    public ProfileResponseDto findApplicantProfile(Long postId, Long participationId, Long memberId) {

        Participation participation = findForHost(postId, participationId, memberId);

        if (participation.getMember().getStatus() == MemberStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "탈퇴한 회원입니다.");
        }

        return profileService.findByMemberId(participation.getMember().getId(), memberId);
    }

    @Override
    @Transactional
    public void validatePayable(Long participationId, Long memberId) {
        Participation participation = participationRepository.findWithLockById(participationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "신청 내역이 존재하지 않습니다."));
        checkPaymentPending(participation, memberId);
        validateApplicable(participation.getPost(), memberId);
    }

    @Override
    @Transactional
    public ParticipationResponseDto completePaid(Long participationId, Long memberId) {
        Participation participation = participationRepository.findById(participationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "신청 내역이 존재하지 않습니다."));
        checkPaymentPending(participation, memberId);

        participation.setStatus(ParticipationStatus.APPLIED);
        participation.setDecidedAt(null);

        Post post = participation.getPost();
        notificationService.notifyParticipate(post.getMember(), participation.getMember(), post, NotificationType.APPLY);
        return ParticipationResponseDto.from(participation);
    }

    private void checkPaymentPending(Participation participation, Long memberId) {
        if (!participation.getMember().getId().equals(memberId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "본인의 신청만 결제할 수 있습니다.");
        }
        if (participation.getStatus() != ParticipationStatus.PAYMENT_PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "결제 대기 중인 신청이 아닙니다.");
        }
    }
}
