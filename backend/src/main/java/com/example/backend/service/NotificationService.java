package com.example.backend.service;

import com.example.backend.model.dto.NotificationDto;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.NotificationTargetType;
import com.example.backend.model.enums.NotificationType;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.NotificationRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.security.MemberSessionsRevoked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {
    private final Long TIME_OUT = 600_000L; // 임의의 겂. 값을 안넣으면 영생
    private final int ADMIN_PAGE_SIZE = 100;

    // 동시 접속 고려해 List로 작성
    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final NotificationRepository notificationRepository;
    private final MemberRepository memberRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PostRepository postRepository;
    private final BlockRepository blockRepository;

    @Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               MemberRepository memberRepository,
                               PostRepository postRepository,
                               ApplicationEventPublisher eventPublisher,
                               BlockRepository blockRepository) {
        this.notificationRepository = notificationRepository;
        this.memberRepository = memberRepository;
        this.postRepository = postRepository;
        this.eventPublisher = eventPublisher;
        this.blockRepository = blockRepository;
    }

    @Transactional
    public void notifyPostCancelRequest(PostCancellationRequest request) {
        Member requester = request.getRequester();
        Post post = request.getPost();
        notifyToAdmin(requester, NotificationType.SYSTEM, NotificationTargetType.POST_CANCELLATION, request.getId(),
                String.format("%s님이 '%s' 모임 취소를 신청했습니다.", requester.getNickname(), post.getTitle()));
    }

    @Transactional
    public void notifyPostExpireToHost(Post post) {
        notify(post.getMember(), null, NotificationType.SYSTEM, NotificationTargetType.POST,
                post.getId(), String.format("%s 모임이 종료 시간까지 마감되지 않아 취소되었습니다.", post.getTitle()));
    }

    @Transactional
    public void notifyRateRequest(Member receiver, Post post) {
        notify(receiver, null, NotificationType.RATING_REQUEST, NotificationTargetType.POST,
                post.getId(), String.format("%s 미팅은 어땠나요? 평가해 주세요", post.getTitle()));
    }

    @Transactional
    public void notifyMatchRequest(Member receiver, Member sender, Post post) {
        if (blockRepository.existsByBlocker_IdAndBlockedUser_Id(receiver.getId(), sender.getId())) {
            notificationRepository.save(Notification.builder()
                    .receiver(receiver).sender(sender)
                    .notificationType(NotificationType.MATCH_REJECTED)
                    .targetType(NotificationTargetType.POST).targetId(post.getId())
                    .content("차단된 회원의 매칭 요청")
                    .isRead(true).createdAt(LocalDateTime.now()).build());
        } else {
            notify(receiver, sender, NotificationType.MATCH_REQUEST,
                    NotificationTargetType.POST, post.getId(),
                    String.format("%s님이 '%s' 에서 매칭을 요청했습니다.", sender.getNickname(), post.getTitle()));
        }
    }

    @Transactional
    public void notifyMatch(Member receiver, Member sender, Long roomId) {
        notify(receiver, sender, NotificationType.MATCH_ACCEPTED,
                NotificationTargetType.CHAT_ROOM, roomId,
                String.format("%s님과 매칭되었습니다.", sender.getNickname()));
    }

    @Transactional
    public void notifyHostExpired(Member member) {
        notify(member, null, NotificationType.SUBSCRIPTION,
                NotificationTargetType.MEMBER, member.getId(), "주선자 구독이 만료되어 권한이 해지되었습니다.");
    }

    @Transactional
    public void notifyHostApply(HostApplication application) {
        Member applicant = application.getMember();
        notifyToAdmin(applicant, NotificationType.SUBSCRIPTION, NotificationTargetType.HOST_APPLICATION,
                applicant.getId(), String.format("%s님이 주선자를 신청했습니다.", applicant.getNickname()));
    }

    @Transactional
    public void notifyHostResult(HostApplication application) {
        String content = switch (application.getStatus()) {
            case APPROVED -> "주선자 신청이 수락되었습니다. 결제 후 권한 이용 가능합니다.";
            case REJECTED -> "주선자 신청이 거절되었습니다. 수정 후 다시 시도해 주세요";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "적절하지 않은 타입입니다.");
        };
        notify(application.getMember(), null,
                NotificationType.SUBSCRIPTION, NotificationTargetType.MEMBER,
                application.getMember().getId(), content);
    }

    @Transactional
    public void notifyReportResult(Report report) {
        String content = report.getStatus() == ReportStatus.RESOLVED
                ? "신고하신 내용을 확인해 조치했습니다."
                : "신고하신 내용을 검토했지만 운영 기준에 해당하지 않아 반려되었습니다.";
        notifySystem(report.getReporter(), content);
    }

    @Transactional
    public void notifyWarning(Member member, int count){
        notifySystem(member, String.format(
                "신고 검토 결과 경고가 1회 부여되었습니다. 현재 누적 경고는 %d회이며, 3회 누적 시 서비스 이용이 정지됩니다.",
                count));
    }

    @Transactional
    public void notifyWarningToSuspension(Member member, int count, LocalDateTime endAt){
        notifySystem(member, String.format(
                "경고가 %d회 누적되어 %s까지 서비스 이용이 정지됩니다.",
                count, endAt.format(DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm"))));
    }

    @Transactional
    public void notifyChatRestricted(Member member, int days) {
        notifySystem(member, String.format(
                "운영 정책 위반으로 %d일간 채팅 메시지 전송이 제한되었습니다.",
                days));
    }

    @Transactional
    public void notifySuspension(Member member, int days) {
        notifySystem(member, String.format(
                "신고 검토 결과 운영 정책 위반이 확인되어 %d일간 서비스 이용이 정지되었습니다.",
                days));
    }

    @Transactional
    public void notifyChatRestrictionLifted(Member member) {
        notifySystem(member, "채팅 제한이 해제되었습니다. 다시 메시지를 전송할 수 있습니다.");
    }

    @Transactional
    public void notifySuspensionLifted(Member member) {
        notifySystem(member, "이용 정지가 해제되었습니다. 다시 서비스를 이용할 수 있습니다.");
    }

    private void notifySystem(Member receiver, String content) {
        notify(receiver, null, NotificationType.SYSTEM, null, null, content);
    }

    @Transactional
    public void notifyFollow(Member receiver, Member sender) {
        notify(receiver, sender, NotificationType.FOLLOW, NotificationTargetType.MEMBER,
                sender.getId(), String.format("%s님이 팔로우했습니다", sender.getNickname()));
    }

    @Transactional
    public void notifyChatRoomCreate(Member receiver, ChatRoom chatRoom) {
        if (receiver.getId().equals(chatRoom.getPost().getMember().getId())) return;
        // sender를 비울 수 없어서 방장 대입.
        notify(receiver, chatRoom.getPost().getMember(), NotificationType.SYSTEM, NotificationTargetType.CHAT_ROOM,
                chatRoom.getRoomId(), String.format("%s 방에 초대되었습니다.", chatRoom.getPost().getTitle()));
    }

    @Transactional
    public void notifyComment(Member receiver, Member sender, Post post) {
        notify(receiver, sender, NotificationType.COMMENT, NotificationTargetType.POST,
                post.getId(), String.format("%s님이 '%s'에 댓글을 달았습니다.", sender.getNickname(), post.getTitle()));
    }

    @Transactional
    public void notifyParticipate(Participation participation, NotificationType type) {
        boolean isFromHost = type == NotificationType.ACCEPT
                || type == NotificationType.REJECT
                || type == NotificationType.RESET
                || type == NotificationType.POST_CANCELLED;

        Member receiver = isFromHost ? participation.getMember() : participation.getPost().getMember();
        Member sender = !isFromHost ? participation.getMember() : participation.getPost().getMember();

        notifyParticipate(receiver, sender, participation.getPost(), type);
    }

    @Transactional
    public void notifyParticipate(Long receiverId, Long senderId, Long postId, NotificationType type) {
        notifyParticipate(
                memberRepository.getReferenceById(receiverId),
                memberRepository.getReferenceById(senderId),
                postRepository.findById(postId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시물이 없습니다.")),
                type);
    }

    @Transactional
    public void notifyParticipate(Member receiver, Member sender, Post post, NotificationType type) {
        String content = switch (type) {
            case APPLY -> String.format("%s님이 %s에 참여 신청했습니다.", sender.getNickname(), post.getTitle());
            case ACCEPT -> String.format("%s 참여 신청이 수락되었습니다.", post.getTitle());
            case REJECT -> String.format("%s 참여 신청이 거절되었습니다.", post.getTitle());
            case CANCEL -> String.format("%s님이 %s 참여 신청을 취소했습니다.", sender.getNickname(), post.getTitle());
            case POST_CANCELLED -> String.format("%s 모집이 취소되었습니다.", post.getTitle());
            case RESET -> String.format("%s 참여 신청이 대기 상태로 변경되었습니다", post.getTitle());
            case BLOCK -> String.format("차단하신 사용자가 해당 %s 모집에 참여 확정되었습니다.", post.getTitle());
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "적절하지 않은 타입입니다.");
        };

        notify(receiver, sender, type, NotificationTargetType.POST, post.getId(), content);
    }

    // 모든 관리자에게 같은 알림 전송
    private void notifyToAdmin(Member sender, NotificationType type,
                               NotificationTargetType targetType, Long targetId, String content) {
        Pageable pageable = PageRequest.of(0, ADMIN_PAGE_SIZE);
        Slice<Member> admins;
        do {
            admins = memberRepository.findAllByRole(MemberRole.ADMIN, pageable);
            admins.forEach(admin -> notify(admin, sender, type, targetType, targetId, content));
            pageable = admins.nextPageable();
        } while (admins.hasNext());
    }

    // 저장은 호출측 트랜잭션에 합류, SSE 전송은 커밋 후 리스너에서 수행
    private void notify(Member receiver, Member sender, NotificationType type,
                        NotificationTargetType targetType, Long targetId, String content) {
        if (sender != null && receiver.getId().equals(sender.getId())) return;
        // 받는 사람이 차단한 회원의 팔로우·댓글 알림은 만들지 않는다 (참여 알림은 수락/거절에 필요해 유지)
        if ((type == NotificationType.FOLLOW || type == NotificationType.COMMENT)
                && blockRepository.existsByBlocker_IdAndBlockedUser_Id(receiver.getId(), sender.getId())) return;

        Notification saved = notificationRepository.save(Notification.builder()
                .receiver(receiver)
                .sender(sender)
                .notificationType(type)
                .targetType(targetType)
                .targetId(targetId)
                .content(content)
                .createdAt(LocalDateTime.now())
                .build());

        eventPublisher.publishEvent(NotificationDto.from(saved));
    }

    @TransactionalEventListener
    public void disconnectRevokedMember(MemberSessionsRevoked event) {
        List<SseEmitter> connections = emitters.remove(event.memberId());
        if (connections != null) connections.forEach(SseEmitter::complete);
    }

    public SseEmitter subscribe(Long memberId) {
        SseEmitter emitter = new SseEmitter(TIME_OUT);
        emitters.computeIfAbsent(memberId, _ -> new CopyOnWriteArrayList<>()).add(emitter);

        Runnable remove = () -> emitters.getOrDefault(memberId, new CopyOnWriteArrayList<>()).remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());

        send(emitter, "connect", "connected");
        return emitter;
    }

    public void send(NotificationDto dto) {
        emitters.getOrDefault(dto.receiverId(), List.of())
                .forEach(e -> send(e, "notification", dto));
    }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(name)
                    .data(data));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }

    @Transactional
    public void read(Long memberId, Long notificationId) {
        Notification noty = notificationRepository.findById(notificationId)
                .filter(n -> n.getReceiver().getId().equals(memberId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "알림 없음"));

        noty.setRead(true);
    }

    @Transactional
    public void readAllByIds(Long memberId, List<Long> ids) {
        if (ids.isEmpty()) return;
        notificationRepository.readAllByIds(memberId, ids);
    }

    @Transactional(readOnly = true)
    public Page<NotificationDto> findUnread(Long memberId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return notificationRepository.findUnreadByReceiverId(memberId, pageable)
                .map(NotificationDto::from);
    }

    // 확정 모임 취소 신청 결과 및 참여자 안내
    @Transactional
    public void notifyPostCancellation(Member receiver, Member reviewer, Post post, String content) {
        notify(receiver, null, NotificationType.SYSTEM, NotificationTargetType.POST, post.getId(), content);
    }
}
