package com.example.backend.model.dto.host;

import com.example.backend.model.entity.HostApplication;
import com.example.backend.model.enums.HostApplicationStatus;

public record HostApplicationDto(Long id,
                                 Long memberId,
                                 String introduction,
                                 HostApplicationStatus status,
                                 String rejectReason) {

    public static HostApplicationDto from(HostApplication application) {
        return new HostApplicationDto(application.getId(),
                application.getMember().getId(),
                application.getIntroduction(),
                application.getStatus(),
                application.getRejectReason());
    }
}
