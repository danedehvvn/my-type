package com.example.backend.model.dto.chat;

import com.example.backend.model.entity.ChatMessage;
import com.example.backend.model.entity.ChatRoom;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.ChatRoomType;

import java.time.format.DateTimeFormatter;

public record ChatRoomSummaryDto(Long roomId,
                                 ChatRoomType type,
                                 String title,
                                 Long postId,
                                 int memberCount,
                                 int unreadCount,
                                 String lastContent,
                                 String lastAt) {   // ISO 문자열: Thymeleaf 인라인이 LocalDateTime 을 직렬화하지 못함

    public static ChatRoomSummaryDto fromDirect(ChatRoom room, Member partner, ChatMessage lastMessage, int unreadCount) {
        return from(room, partner != null? partner.getNickname() : "알 수 없음",
                null, partner != null ? 2 : 1, unreadCount, lastMessage);
    }

    public static ChatRoomSummaryDto fromGroup(ChatRoom room, int memberCount, ChatMessage lastMessage, int unreadCount) {
        Post post = room.getPost();
        return from(room, post != null ? post.getTitle() : "알 수 없음",
                post != null ? post.getId() : null, memberCount, unreadCount, lastMessage);
    }

    private static ChatRoomSummaryDto from(ChatRoom room, String title, Long postId,
                                    int memberCount, int unreadCount, ChatMessage lastMessage) {
        return new ChatRoomSummaryDto(
                room.getRoomId(),
                room.getRoomType(),
                title, postId,
                memberCount,
                unreadCount,
                lastMessage != null ? lastMessage.getContent() : null,
                lastAtOf(lastMessage));
    }

    // 소켓 메시지 createdAt(Jackson 직렬화)과 같은 형식이어야 JS 정렬(문자열 비교)이 맞는다
    private static String lastAtOf(ChatMessage lastMessage) {
        return lastMessage != null ? lastMessage.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) : null;
    }
}
