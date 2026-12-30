package com.example.backend.model.dto.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true) // 토스 필드 중 안쓰는것 무시
public record TossConfirmResponseDto(
        String paymentKey,
        String orderId,
        String status,
        int totalAmount,
        String method
) {
}
