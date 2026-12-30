package com.example.backend.model.dto.post;

public record PostImageContentDto(
        String key,
        byte[] bytes,
        String contentType
) {
}