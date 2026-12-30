package com.example.backend.model.dto.host;

import com.example.backend.model.entity.HostApplication;
import com.example.backend.model.enums.HostApplicationStatus;
import com.example.backend.model.enums.VerifyType;

import java.util.Set;

public record HostReviewDto(Long id,
                            Long memberId,
                            String introduction,
                            HostApplicationStatus status,
                            String rejectReason,
                            boolean phoneVerified,
                            boolean regionVerified) {

    public static HostReviewDto from(HostApplication application, Set<VerifyType> verifiedTypes) {
        return new HostReviewDto(application.getId(),
                application.getMember().getId(),
                application.getIntroduction(),
                application.getStatus(),
                application.getRejectReason(),
                verifiedTypes.contains(VerifyType.PHONE),
                verifiedTypes.contains(VerifyType.REGION));
    }
}
