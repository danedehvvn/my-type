package com.example.backend.model.dto.payment;

import com.example.backend.model.entity.Payment;
import com.example.backend.model.enums.PaymentStatus;
import com.example.backend.model.enums.PaymentType;

import java.time.LocalDateTime;

public record PaymentHistoryResponseDto (
    Long paymentId,
    PaymentType paymentType,
    String title,
    int amount,
    String method,
    PaymentStatus status,
    LocalDateTime paidAt,
    LocalDateTime refundedAt
) {
    private static final String PARTICIPATION_TITLE = "참가비";

    public static PaymentHistoryResponseDto from(Payment payment) {
        String title = (payment.getPlan() != null)
                ? payment.getPlan().getName()
                : PARTICIPATION_TITLE;
        return new PaymentHistoryResponseDto(
                payment.getId(),
                payment.getPaymentType(),
                title,
                payment.getAmount(),
                payment.getMethod(),
                payment.getStatus(),
                payment.getPaidAt(),
                payment.getRefundedAt()
        );
    }
}
