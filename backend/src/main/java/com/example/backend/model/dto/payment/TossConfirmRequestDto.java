package com.example.backend.model.dto.payment;

public record TossConfirmRequestDto(
        String paymentKey,
        String orderId,
        int amount
) {
}
