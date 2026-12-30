package com.example.backend.model.dto.payment;

import com.example.backend.model.enums.PaymentStatus;

import java.util.List;

public record HostSettlementResponseDto(
        int settledTotal,                  // 정산 완료
        int pendingTotal,                  // 정산 예정
        List<HostSettlementItemDto> items  // 최근 결제 순 목록
) {
    public static HostSettlementResponseDto from(List<HostSettlementItemDto> items) {
        int settled = sum(items, PaymentStatus.SETTLED);
        int pending = sum(items, PaymentStatus.PAID);
        return new HostSettlementResponseDto(settled, pending, items);
    }

    private static int sum(List<HostSettlementItemDto> items, PaymentStatus status) {
        return items.stream()
                .filter(item -> item.status() == status)
                .mapToInt(HostSettlementItemDto::amount)
                .sum();
    }
}
