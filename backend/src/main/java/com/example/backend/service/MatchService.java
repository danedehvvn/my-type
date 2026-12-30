package com.example.backend.service;

import com.example.backend.model.dto.MatchDto;
import com.example.backend.model.dto.chat.ChatRoomDto;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.NotificationRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.repository.PostRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class MatchService {

    private final PostRepository postRepository;
    private final ParticipationRepository participationRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final ChatRoomService chatRoomService;
    private final BlockRepository blockRepository;

    @Autowired
    public MatchService(PostRepository postRepository,
                        ParticipationRepository participationRepository, NotificationRepository notificationRepository, NotificationService notificationService, ChatRoomService chatRoomService, BlockRepository blockRepository) {
        this.postRepository = postRepository;
        this.participationRepository = participationRepository;
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
        this.chatRoomService = chatRoomService;
        this.blockRepository = blockRepository;
    }

    @Transactional
    public MatchDto request(Long postId, Long senderId, Long receiverId) {
        if(Objects.equals(senderId, receiverId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "본인에게는 요청할 수 없습니다.");
        Post post = postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 게시글이 없습니다."));
        checkEndedMeeting(post);

        Member sender = findPostAttender(postId, senderId);

        Member receiver = findPostAttender(postId, receiverId);
        if(receiver.getGender().equals(sender.getGender())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "동성에게는 요청할 수 없습니다.");
        }
        if(blockRepository.existsByBlocker_IdAndBlockedUser_Id(senderId, receiverId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "차단된 사용자에겐 요청할 수 없습니다.");
        }

        Optional<Notification> optionalNotification = notificationRepository.findByPostIdBetween(postId, senderId, receiverId);
        // 매칭 요청을 받지 못했으면 요청 보냄
        if(optionalNotification.isEmpty()) {
            notificationService.notifyMatchRequest(receiver, sender, post);
            return MatchDto.sent(receiver);
        }

        // 매칭 요청을 받았으면 수락
        Notification notification = optionalNotification.get();
        if(notification.getNotificationType() == NotificationType.MATCH_REQUEST
            && notification.getReceiver().getId().equals(senderId)) {

            if(blockRepository.existsByBlocker_IdAndBlockedUser_Id(receiverId, senderId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이용할 수 없는 회원입니다.");
            }
            // 재요청시 중복 생성 방지
            notification.setNotificationType(NotificationType.MATCH_ACCEPTED);
            notification.setRead(true);

            ChatRoomDto chatRoom = chatRoomService.createDirectRoom(sender, receiver);

            notificationService.notifyMatch(receiver, sender, chatRoom.id());
            return MatchDto.matched(receiver);
        }
        // 그 외 경우에는 에러
        throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리된 요청입니다.");
    }

    @Transactional
    public MatchDto reject(Long postId, Long senderId, Long receiverId) {
        postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 게시글이 없습니다."));

        Notification notification = notificationRepository.findByPostIdBetween(postId, senderId, receiverId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 요청이 없습니다."));

        if(notification.getNotificationType() == NotificationType.MATCH_REQUEST
                && notification.getReceiver().getId().equals(senderId)) {
            // 재요청시 중복 생성 방지
            notification.setNotificationType(NotificationType.MATCH_REJECTED);
            notification.setRead(true);

            return MatchDto.reject(notification.getSender());
        }
        // 그 외 경우에는 에러
        throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리된 요청입니다.");
    }

    @Transactional(readOnly = true)
    public List<MatchDto> findAllMatchable(Long postId, Long memberId) {
        Post post = postRepository.findByIdAndDeletedAtIsNull(postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 게시글이 없습니다."));
        checkEndedMeeting(post);
        Member me = findPostAttender(postId, memberId);

        Set<Long> blockedIds = blockRepository.findBlockedIds(memberId);
        // 회원 번호 알림 미리 매칭
        Map<Long, Notification> matches = new HashMap<>();
        for (Notification n : notificationRepository.findAllMatches(postId, memberId)) {
            Long senderId = n.getSender().getId();
            // 차단한 사람의 요청은 보여주지 않음
            if(blockedIds.contains(senderId)) continue;

            matches.put(senderId.equals(memberId) ? n.getReceiver().getId() : n.getSender().getId(), n);
        }

        return participationRepository
                .findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(postId, ParticipationStatus.ACCEPTED)
                .stream()
                .map(Participation::getMember)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE && !m.getGender().equals(me.getGender()))
                .map(m -> MatchDto.of(m, matches.get(m.getId())))
                .toList();
    }

    private void checkEndedMeeting(Post post) {
        if(post.getMatchType() != MatchType.MEETING || post.getStatus() == PostStatus.CANCELLED
            || post.getMeetAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "종료된 미팅에서만 매칭할 수 있습니다.");
        }
    }

    private Member findPostAttender(Long postId, Long memberId) {
        return participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .filter(p -> !p.isHost() && p.getStatus() == ParticipationStatus.ACCEPTED)
                .map(Participation::getMember)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "해당 게시글의 참여자가 아닙니다."));
    }
}
