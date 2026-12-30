package com.example.backend.model.dto.payment;

// 프론트의 승인 요청
public record PaymentConfirmRequestDto(
        String paymentKey,
        String orderId,
        Integer amount
) {
}
