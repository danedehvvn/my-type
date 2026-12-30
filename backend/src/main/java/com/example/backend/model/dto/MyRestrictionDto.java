package com.example.backend.model.dto;

import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.enums.RestrictionType;

import java.time.LocalDateTime;

public record MyRestrictionDto(Long id, RestrictionType restrictionType, String reason,
                               LocalDateTime startAt, LocalDateTime endAt, boolean active,
                               LocalDateTime liftedAt, String liftReason) {

    public static MyRestrictionDto from(MemberRestriction restriction, LocalDateTime now) {
        return new MyRestrictionDto(restriction.getId(), restriction.getRestrictionType(), restriction.getReason(),
                restriction.getStartAt(), restriction.getEndAt(), restriction.isActiveAt(now),
                restriction.getLiftedAt(), restriction.getLiftReason());
    }
}
