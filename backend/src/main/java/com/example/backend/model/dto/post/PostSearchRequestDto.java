package com.example.backend.model.dto.post;

import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record PostSearchRequestDto(
        MatchType matchType,
        PostStatus status,
        String region,
        String category,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
        String keyword,
        Boolean mine
) {
}