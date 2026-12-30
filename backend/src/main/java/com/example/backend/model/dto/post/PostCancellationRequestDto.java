package com.example.backend.model.dto.post;

import com.example.backend.model.entity.PostCancellationRequest;
import com.example.backend.model.enums.PostCancellationStatus;

import java.time.LocalDateTime;

public record PostCancellationRequestDto(
        Long requestId,
        Long postId,
        String postTitle,
        Long requesterId,
        String requesterNickname,
        String reason,
        PostCancellationStatus status,
        Long reviewerId,
        String reviewReason,
        LocalDateTime requestedAt,
        LocalDateTime decidedAt
) {

    public static PostCancellationRequestDto from(
            PostCancellationRequest request
    ) {
        return new PostCancellationRequestDto(
                request.getId(),
                request.getPost().getId(),
                request.getPost().getTitle(),
                request.getRequester().getId(),
                request.getRequester().getNickname(),
                request.getReason(),
                request.getStatus(),
                request.getReviewer() == null
                        ? null
                        : request.getReviewer().getId(),
                request.getReviewReason(),
                request.getRequestedAt(),
                request.getDecidedAt()
        );
    }
}