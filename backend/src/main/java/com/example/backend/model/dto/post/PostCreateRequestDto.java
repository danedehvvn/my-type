package com.example.backend.model.dto.post;

import com.example.backend.model.enums.MatchType;

import java.time.LocalDateTime;

public record PostCreateRequestDto(
        MatchType matchType,
        String title,
        String content,
        String meetingPurpose,
        String region,
        String place,
        LocalDateTime meetAt,
        Integer maleCapacity,
        Integer femaleCapacity,
        Integer fee
) {
}