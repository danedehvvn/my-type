package com.example.backend.model.dto.verification;

import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;

import java.time.LocalDateTime;

public record VerificationResponseDto(VerifyType verifyType, VerificationStatus status,
                                      String verifiedValue, LocalDateTime verifiedAt) {

    public static VerificationResponseDto from(Verification verification) {
        return new VerificationResponseDto(verification.getVerifyType(),
                verification.getStatus(),
                verification.getVerifiedValue(),
                verification.getVerifiedAt());
    }
}
