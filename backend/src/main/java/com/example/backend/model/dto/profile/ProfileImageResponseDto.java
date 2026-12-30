package com.example.backend.model.dto.profile;

import java.time.LocalDateTime;

public record ProfileImageResponseDto(
        Long imageId,
        String imageUrl,
        boolean representative,
        LocalDateTime createdAt
) {
}