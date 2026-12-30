package com.example.backend.model.dto.post;

public record PostLikeResponseDto(
        Long postId,
        long likeCount,
        boolean liked
) {
}