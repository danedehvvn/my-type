package com.example.backend.model.dto;

import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.enums.RestrictionType;

import java.time.LocalDateTime;

public record RestrictionResponseDto(Long id, Long memberId, String nickname, Long reportId, String reason,
                                     RestrictionType restrictionType, LocalDateTime startAt, LocalDateTime endAt, boolean active,
                                     LocalDateTime liftedAt, String liftedByNickname, String liftReason) {

    public static RestrictionResponseDto from(MemberRestriction restriction, LocalDateTime now) {
        Long reportId = restriction.getReport() == null ? null : restriction.getReport().getId();
        return new RestrictionResponseDto(restriction.getId(), restriction.getMember().getId(),
                restriction.getMember().getNickname(), reportId, restriction.getReason(),
                restriction.getRestrictionType(), restriction.getStartAt(), restriction.getEndAt(), restriction.isActiveAt(now),
                restriction.getLiftedAt(),
                restriction.getLiftedBy() == null ? null : restriction.getLiftedBy().getNickname(),
                restriction.getLiftReason());
    }
}
