package com.example.backend.model.dto;

import com.example.backend.model.enums.ReportTargetType;

public record ReportDto(ReportTargetType targetType, String targetId,
                        String reason, String detail) {
}
