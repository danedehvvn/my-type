package com.example.backend.model.dto;

public record MemberRestrictionDto(Long reportId, String reason, Integer days) {

    public static MemberRestrictionDto from(Long reportId, String reason, Integer days) {
        return new MemberRestrictionDto(reportId, reason, days);
    }
}
