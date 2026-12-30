package com.example.backend.model.dto;

import com.example.backend.model.entity.Comment;

import java.time.LocalDateTime;
import java.util.List;

public record CommentDto(
        Long id,
        Long parentId,
        Long memberId,
        String nickname,
        String content,
        Boolean deleted,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<CommentDto> children
) {
    private static final String DELETED_CONTENT = "삭제된 댓글입니다";

    public static CommentDto from(Comment c, List<CommentDto> replies) {
        boolean deleted = c.getDeletedAt() != null;
        return new CommentDto(
                c.getId(),
                c.getParent() == null ? null : c.getParent().getId(),
                c.getMember().getId(),
                c.getMember().getNickname(),
                deleted ? DELETED_CONTENT : c.getContent(),
                deleted,
                c.getCreatedAt(),
                c.getUpdatedAt(),
                replies
        );
    }

    public static CommentDto from(Comment c) {
        return from(c, List.of());
    }
}
