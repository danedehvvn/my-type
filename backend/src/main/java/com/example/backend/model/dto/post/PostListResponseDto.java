package com.example.backend.model.dto.post;

import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;

import java.time.LocalDateTime;

public record PostListResponseDto(
        Long postId,
        Long memberId,
        String nickname,
        MatchType matchType,
        String title,
        String region,
        LocalDateTime meetAt,
        int maleCapacity,
        int femaleCapacity,
        PostStatus status,
        int fee,
        int viewCount,
        LocalDateTime createdAt,
        LocalDateTime closedAt,
        long likeCount,
        boolean liked,
        String imageUrl
) {
}