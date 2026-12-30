package com.example.backend.model.dto;

import com.example.backend.model.entity.Report;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.enums.ReportTargetType;

import java.time.LocalDateTime;

public record MyReportDto(Long id, ReportTargetType targetType, String reason, String detail,
                          ReportStatus status, LocalDateTime createdAt, LocalDateTime handledAt) {

    public static MyReportDto from(Report report) {
        return new MyReportDto(report.getId(), report.getTargetType(), report.getReason(), report.getDetail(),
                report.getStatus(), report.getCreatedAt(), report.getHandledAt());
    }
}
