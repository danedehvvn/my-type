package com.example.backend.model.dto.verification;

import java.time.LocalDateTime;

public record PhotoVerificationDto(Long verificationId,
                                   Long memberId,
                                   String nickname,
                                   Long representativeImageId,
                                   LocalDateTime appliedAt) {
}
