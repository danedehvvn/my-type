package com.example.backend.model.dto;

import com.example.backend.model.entity.Subscription;
import com.example.backend.model.enums.PlanType;
import org.springframework.cglib.core.Local;

import java.time.LocalDateTime;

public record SubscriptionResponseDto(
        Long subscriptionId,
        PlanType planType,
        String planName,
        LocalDateTime startAt,
        LocalDateTime endAt,
        boolean autoRenew
) {
    public static SubscriptionResponseDto from(Subscription subscription) {
        return new SubscriptionResponseDto(
                subscription.getId(),
                subscription.getPlan().getPlanType(),
                subscription.getPlan().getName(),
                subscription.getStartAt(),
                subscription.getEndAt(),
                subscription.isAutoRenew()
        );
    }
}
