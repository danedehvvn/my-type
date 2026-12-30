package com.example.backend.model.dto.post;

import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;

import java.time.LocalDateTime;

public record PostListQueryDto(
        Long postId,
        Long memberId,
        String nickname,
        MatchType matchType,
        String title,
        String region,
        LocalDateTime meetAt,
        byte maleCapacity,
        byte femaleCapacity,
        PostStatus status,
        int fee,
        int viewCount,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        String imageKey
) {
}