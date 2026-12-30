package com.example.backend.model.dto.payment;

import com.example.backend.model.enums.PaymentStatus;

import java.time.LocalDateTime;

public record HostSettlementItemDto(
        Long paymentId,             // 결제 번호
        Long postId,                // 어느 글의 참가비인지
        String postTitle,           // 글 제목
        int amount,                 // 금액
        PaymentStatus status,       // PAID = 정산 예정, SETTLED = 정산 완료
        LocalDateTime paidAt,       // 신청자가 결제한 시각
        LocalDateTime settledAt     // 정산된 시각
) {
}
