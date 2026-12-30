package com.example.backend.model.dto;

import com.example.backend.model.enums.PlanType;
import com.example.backend.model.entity.SubscriptionPlan;

public record SubscriptionPlanResponseDto(
        Long planId,        // 상품 ID
        PlanType planType,  // 사용자 타입인지, 주선자 타입인지
        String name,        // 상품명
        int price,          // 가격
        int durationDays,   // 이용 기간(30일)
        String description  // 설명
) {

    // 엔티티 -> DTO 변환
    public static SubscriptionPlanResponseDto from(SubscriptionPlan plan) {
        return new SubscriptionPlanResponseDto(
                plan.getPlanId(),
                plan.getPlanType(),
                plan.getName(),
                plan.getPrice(),
                plan.getDurationDays(),
                plan.getDescription()
        );
    }
}
