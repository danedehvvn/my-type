package com.example.backend.model.dto;

import com.example.backend.model.entity.Tag;
import com.example.backend.model.enums.TagType;

public record TagResponseDto(
    Long tagId,
    TagType tagType,
    String name
) {
    // 엔티티 -> 응답 DTO 변환
    public static TagResponseDto from(Tag tag) {
        return new TagResponseDto(
                tag.getId(),
                tag.getTagType(),
                tag.getName()
        );
    }
}
