package com.example.backend.model.dto.chat;

import com.example.backend.model.entity.ChatMessage;
import com.example.backend.model.enums.ChatMessageType;

import java.time.LocalDateTime;

public record ChatMessageResponseDto(Long messageId,
                                     Long roomId,
                                     Long senderId,
                                     String senderNickName,
                                     String content,
                                     ChatMessageType messageType,
                                     LocalDateTime createdAt) {

    public static ChatMessageResponseDto from(ChatMessage message) {
        boolean system = message.getMessageType() == ChatMessageType.SYSTEM;
        return new ChatMessageResponseDto(
                message.getMessageId(),
                message.getRoom().getRoomId(),
                system ? null : message.getSender().getId(),
                system ? null : message.getSender().getNickname(),
                message.getContent(),
                message.getMessageType(),
                message.getCreatedAt()
        );
    }
}
