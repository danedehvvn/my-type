package com.example.backend.model.dto;

import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Report;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.enums.ReportTargetType;

import java.time.LocalDateTime;

public record ReportResponseDto(Long reportId, Long reporterId, Long reportedMemberId, ReportTargetType targetType, String targetId,
                                String reason, String detail, ReportStatus status, LocalDateTime handledAt,
                                LocalDateTime createdAt, LocalDateTime updatedAt, String targetSnapshot) {

    public static ReportResponseDto from(Report report) {
        return of(report, null);
    }

    public static ReportResponseDto withSnapshot(Report report) {
        return of(report, report.getTargetSnapshot());
    }

    private static ReportResponseDto of(Report report, String targetSnapshot) {
        return new ReportResponseDto(report.getId(), report.getReporter().getId(), report.getReportedMember().getId(), report.getTargetType(), report.getTargetId(),
                report.getReason(), report.getDetail(), report.getStatus(), report.getHandledAt(), report.getCreatedAt(), report.getUpdatedAt(), targetSnapshot);
    }
}
