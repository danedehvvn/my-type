package com.example.backend.model.dto.chat;

import com.example.backend.model.entity.ChatRoom;
import com.example.backend.model.entity.ChatRoomMember;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.ChatRoomType;

import java.util.List;

public record ChatRoomDto(Long id,
                          ChatRoomType roomType,
                          List<MemberDto> members,
                          List<ChatMessageResponseDto> chats,
                          boolean readOnly) {

    public static ChatRoomDto from(ChatRoom room, List<Member> members) {
        return new ChatRoomDto(room.getRoomId(), room.getRoomType(),
                members.stream().map(m -> new MemberDto(m.getId(), m.getNickname(), null)).toList(),
                List.of(),
                false);
    }

    public record MemberDto(Long memberId, String nickname, Long lastReadMessageId) {
        public static MemberDto from(ChatRoomMember m) {
            return new MemberDto(m.getMember().getId(), m.getMember().getNickname(), m.getLastReadMessageId());
        }
    }
}
