package com.example.backend.model.dto.payment;

import com.example.backend.model.entity.Payment;

// 프론트에서 토스로 전달
public record PaymentOrderResponseDto(
        String orderNo,
        String orderName,
        int amount
) {
    public static PaymentOrderResponseDto from(Payment payment) {
        return new PaymentOrderResponseDto(
                payment.getOrderNo(),
                payment.getPlan().getName(),
                payment.getAmount()
        );
    }
}
