package com.example.backend.model.dto.post;

import java.time.LocalDateTime;

//수정에서는 매칭타입을 변경 할 수 없다.
public record PostUpdateRequestDto(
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