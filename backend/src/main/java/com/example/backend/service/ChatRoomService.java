package com.example.backend.service;

import com.example.backend.model.dto.chat.ChatMessageResponseDto;
import com.example.backend.model.dto.chat.ChatReadDto;
import com.example.backend.model.dto.chat.ChatRoomDto;
import com.example.backend.model.dto.chat.ChatRoomSummaryDto;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ChatRoomService {
    private final int MESSAGE_LIMIT = 50;
    private static final int CHAT_ROOM_CREATION_DELAY_HOURS = 1;

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final PostRepository postRepository;
    private final ParticipationRepository participationRepository;
    private final MemberRestrictionRepository memberRestrictionRepository;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final SimpMessagingTemplate messagingTemplate;
    private final BlockService blockService;

    @Autowired
    public ChatRoomService(ChatRoomRepository chatRoomRepository,
                           ChatRoomMemberRepository chatRoomMemberRepository,
                           ChatMessageRepository chatMessageRepository,
                           PostRepository postRepository,
                           ParticipationRepository participationRepository,
                           MemberRestrictionRepository memberRestrictionRepository,
                           NotificationService notificationService,
                           ApplicationEventPublisher eventPublisher,
                           SimpMessagingTemplate messagingTemplate,
                           BlockService blockService) {
        this.chatRoomRepository = chatRoomRepository;
        this.chatRoomMemberRepository = chatRoomMemberRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.postRepository = postRepository;
        this.participationRepository = participationRepository;
        this.memberRestrictionRepository = memberRestrictionRepository;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.messagingTemplate = messagingTemplate;
        this.blockService = blockService;
    }

    @Transactional
    public ChatRoomDto create(Long postId) {

        // 1. 게시글 조회 및 잠금
        Post post = postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시물이 없습니다."));

        // 2. 모집 상태 확인
        if (post.getStatus() != PostStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "모집 마감된 게시글만 채팅방을 만들 수 있습니다.");
        }

        // 3. 중복 채팅방 생성 방지
        if (chatRoomRepository.existsByPost_Id(postId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 채팅방이 생성된 게시글입니다.");
        }

        // 4. 미팅은 마감 후 1시간이 지나야 생성 가능
        if (post.getMatchType() == MatchType.MEETING
                && (post.getClosedAt() == null
                || LocalDateTime.now().isBefore(
                post.getClosedAt().plusHours(CHAT_ROOM_CREATION_DELAY_HOURS)))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "아직 채팅방을 생성할 수 없습니다.");
        }

        // 5. 확정 참여자 조회
        List<Member> members = new ArrayList<>();
        members.add(post.getMember());

        participationRepository
                .findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(postId, ParticipationStatus.ACCEPTED)
                .forEach(p -> members.add(p.getMember()));

        // 6. 확정 참여자가 없는 채팅방 생성 방지
        if (members.size() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "확정된 참여자가 없습니다.");
        }

        ChatRoomType roomType =
                post.getMatchType() == MatchType.MEETING ? ChatRoomType.GROUP : ChatRoomType.DIRECT;

        ChatRoom room = saveRoom(roomType, post, members);

        members.forEach(m -> notificationService.notifyChatRoomCreate(m, room));

        return ChatRoomDto.from(room, members);
    }

    @Transactional
    public ChatRoomDto createDirectRoom(Member first, Member second) {
        List<Member> members = List.of(first, second);
        ChatRoom room = chatRoomRepository.findDirectByBothId(first.getId(), second.getId())
                .orElseGet(() -> {
                    // 단체방이 이미 존재하므로 null 처리
                    return saveRoom(ChatRoomType.DIRECT, null, members);
                });
        return ChatRoomDto.from(room, members);
    }

    private ChatRoom saveRoom(ChatRoomType roomType, Post post, List<Member> members) {
        ChatRoom room = chatRoomRepository.save(ChatRoom.builder()
                .roomType(roomType)
                .post(post)
                .build());

        chatRoomMemberRepository.saveAll(members.stream()
                .map(m -> ChatRoomMember.builder().room(room).member(m).build())
                .toList());

        chatMessageRepository.save(ChatMessage.builder()
                .messageType(ChatMessageType.SYSTEM)
                .content("채팅방이 생성되었습니다.")
                .room(room)
                .sender(members.getFirst())
                .build());

        return room;
    }

    @Transactional
    public void leave(Long roomId, Long memberId) {
        ChatRoomMember member = chatRoomMemberRepository
                .findActiveByRoomIdAndMemberId(roomId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 id의 활성화된 사용자가 없습니다."));

        member.setLeftAt(LocalDateTime.now());

        ChatMessage leaveMessage = chatMessageRepository.save(ChatMessage.builder()
                .room(member.getRoom())
                .sender(member.getMember())
                .messageType(ChatMessageType.SYSTEM)
                .content(member.getMember().getNickname() + "님이 나갔습니다.")
                .build());

        eventPublisher.publishEvent(ChatMessageResponseDto.from(leaveMessage));
    }

    @Transactional
    public ChatMessageResponseDto send(Long roomId, Long memberId, String content) {

        LocalDateTime now = LocalDateTime.now();
        // 정지 전에 연결한 WebSocket에서도 메시지 전송을 막는다.
        if (memberRestrictionRepository.findFinalRestriction(now, memberId, RestrictionType.SUSPENSION).isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이용 정지 기간에는 메시지를 보낼 수 없습니다.");
        }
        memberRestrictionRepository.findFinalRestriction(now, memberId, RestrictionType.CHAT_RESTRICTION)
                .ifPresent(restriction -> {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "채팅이 제한되었습니다. 남은 시간: "
                            + formatRemainig(Duration.between(now, restriction.getEndAt())));
                });


        if (content == null || content.isBlank() || content.length() > 1000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "문장 길이가 맞지 않습니다.");

        ChatRoomMember roomMember = chatRoomMemberRepository.findActiveByRoomIdAndMemberId(roomId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "채팅방 멤버 아닙니다."));

        validatePartnerNotBlocked(roomMember.getRoom(), memberId);

        // 취소된 모임의 채팅방 메시지 전송 제한
        Post linkedPost = roomMember.getRoom().getPost();

        if (linkedPost != null) {
            Post post = postRepository.findByIdForShare(linkedPost.getId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT, "이용할 수 없는 모임의 채팅방입니다."));

            if (post.getStatus() == PostStatus.CANCELLED) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,"취소된 모임의 채팅방에서는 메시지를 전송할 수 없습니다.");
            }
        }


        ChatMessage message = ChatMessage.builder()
                .room(roomMember.getRoom())
                .sender(roomMember.getMember())
                .messageType(ChatMessageType.TEXT)
                .content(content).build();

        ChatMessage saved = chatMessageRepository.save(message);
        // 메시지를 보낸 사람은 이 메시지까지 모두 읽은 것으로 본다
        roomMember.setLastReadMessageId(saved.getMessageId());
        return ChatMessageResponseDto.from(saved);
    }

    @Transactional(readOnly = true)
    public ChatRoomDto findById(Long roomId, Long memberId) {
        ChatRoom room = chatRoomMemberRepository.findActiveByRoomIdAndMemberId(roomId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "채팅방 멤버 아닙니다."))
                .getRoom();

        List<ChatRoomDto.MemberDto> members = chatRoomMemberRepository.findAllActiveByRoomId(roomId)
                .stream()
                .map(ChatRoomDto.MemberDto::from).toList();

        // 입장 시에 가장 최신 message만 로드하기 위해 before에 Long.MAX_VALUE 대입;
        List<ChatMessageResponseDto> chats = loadPage(roomId, Long.MAX_VALUE);

// 취소 또는 삭제된 모임의 채팅방은 읽기 전용으로 제공
        boolean readOnly = room.getPost() != null
                && (room.getPost().getStatus() == PostStatus.CANCELLED
                || room.getPost().getDeletedAt() != null);

        return new ChatRoomDto(room.getRoomId(), room.getRoomType(), members, chats, readOnly);
    }


    @Transactional
    public void leaveAllByMemberId(Long memberId) {
        List<ChatRoomMember> members = chatRoomMemberRepository.findAllByRoomMemberId(memberId);

        LocalDateTime now = LocalDateTime.now();
        members.stream()
                .map(member -> {
                    member.setLeftAt(now);
                    return chatMessageRepository.save(ChatMessage.builder()
                            .room(member.getRoom())
                            .sender(member.getMember())
                            .messageType(ChatMessageType.SYSTEM)
                            .content(member.getMember().getNickname() + "님이 나갔습니다.")
                            .build());
                })
                .map(ChatMessageResponseDto::from)
                .forEach(eventPublisher::publishEvent);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponseDto> getMessages(Long roomId, Long memberId, Long before) {
        chatRoomMemberRepository.findActiveByRoomIdAndMemberId(roomId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "채팅방 멤버 아닙니다."));
        return loadPage(roomId, before);
    }

    @TransactionalEventListener
    public void broadcast(ChatMessageResponseDto message) {
        messagingTemplate.convertAndSend("/topic/" + message.roomId(), message);
    }

    @Transactional(readOnly = true)
    public List<ChatRoomSummaryDto> findAllSummaryByMemberId(Long memberId) {
        return chatRoomRepository.findAllByMemberId(memberId)
                .stream().map(room -> {
                    int unreadCount = chatMessageRepository.countUnreadMessage(room.getRoomId(), memberId);
                    ChatMessage lastMessage = chatMessageRepository
                            .findLastByRoomId(room.getRoomId())
                            .orElse(null);
                    return switch (room.getRoomType()) {
                        // 미팅방인 경우
                        case GROUP -> ChatRoomSummaryDto.fromGroup(room,
                                chatRoomMemberRepository.countAllActiveByRoomId(room.getRoomId()),
                                lastMessage, unreadCount);
                        // 소개팅인 경우
                        case DIRECT -> {
                            Member partner = chatRoomMemberRepository.findAllActiveByRoomId(room.getRoomId())
                                    .stream().map(ChatRoomMember::getMember)
                                    .filter(m -> !Objects.equals(m.getId(), memberId))
                                    .findFirst().orElse(null);
                            yield ChatRoomSummaryDto.fromDirect(room, partner, lastMessage, unreadCount);
                        }
                    };
                }).toList();
    }

    // 최종 읽은 메시지 업데이트
    @Transactional
    public void markAsRead(Long roomId, Long memberId) {
        ChatRoomMember member = chatRoomMemberRepository.findActiveByRoomIdAndMemberId(roomId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "채팅방 멤버가 아닙니다."));
        chatMessageRepository.findLastByRoomId(roomId)
                .map(ChatMessage::getMessageId)
                .filter(lastId -> !lastId.equals(member.getLastReadMessageId())) // 바뀐게 없으면 넘어가기
                .ifPresent(lastId -> {
                    member.setLastReadMessageId(lastId);
                    eventPublisher.publishEvent(new ChatReadDto(roomId, memberId, lastId));
                });
    }

    @TransactionalEventListener
    public void broadcastRead(ChatReadDto dto) {
        messagingTemplate.convertAndSend("/topic/" + dto.roomId() + "/read", dto);
    }

    // 1:1 채팅은 둘 중 한 명이라도 차단했으면 메시지를 보낼 수 없다 (단체 채팅은 미팅 진행을 위해 막지 않는다)
    private void validatePartnerNotBlocked(ChatRoom room, Long memberId) {
        if (room.getRoomType() != ChatRoomType.DIRECT) return;

        chatRoomMemberRepository.findAllActiveByRoomId(room.getRoomId())
                .stream()
                .map(m -> m.getMember().getId())
                .filter(id -> !id.equals(memberId))
                .forEach(partnerId -> blockService.validateNotBlocked(memberId, partnerId));
    }

    private List<ChatMessageResponseDto> loadPage(Long roomId, Long before) {
        // 페이징을 위해 DESC 로 읽은 걸 화면 순서(ASC)로 전환
        return chatMessageRepository.findAllByRoomIdAndIdBefore(roomId, before, MESSAGE_LIMIT)
                .stream().map(ChatMessageResponseDto::from)
                .toList().reversed();
    }

    private String formatRemainig(Duration remaining) {
        return String.format("%d시간 %d분 %d초",
                remaining.toHours(), remaining.toMinutesPart(), remaining.toSecondsPart());
    }

    // 확정 모임 취소 시 채팅방에 시스템 메시지 등록
    @Transactional
    public void notifyConfirmedCancellation(Post post, Member reviewer) {
        ChatRoom room = chatRoomRepository.findByPost_Id(post.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "모임에 연결된 채팅방이 존재하지 않습니다."
                ));

        ChatMessage message = chatMessageRepository.save(
                ChatMessage.builder()
                        .room(room)
                        .sender(reviewer)
                        .messageType(ChatMessageType.SYSTEM)
                        .content("관리자 승인으로 모임이 취소되었습니다. 기존 대화 기록만 조회할 수 있습니다.")
                        .build()
        );

        eventPublisher.publishEvent(
                ChatMessageResponseDto.from(message)
        );
    }

    // 게시글에 연결된 채팅방 생성 여부
    @Transactional(readOnly = true)
    public boolean hasChatRoom(Long postId) {
        return chatRoomRepository.existsByPost_Id(postId);
    }
}
