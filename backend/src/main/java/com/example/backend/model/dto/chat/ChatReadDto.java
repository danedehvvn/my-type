package com.example.backend.model.dto.chat;

public record ChatReadDto(Long roomId,
                          Long memberId,
                          Long lastReadMessageId) {
}
