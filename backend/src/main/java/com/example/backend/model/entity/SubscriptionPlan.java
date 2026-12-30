package com.example.backend.model.entity;

import com.example.backend.model.enums.PlanType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "subscription_plans")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)

public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "plan_id")
    private Long planId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_type", nullable = false, length = 20)
    private PlanType planType;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    // 새 상품을 추가할 때 사용하는 생성자
    public SubscriptionPlan(PlanType planType, String name, int price, int durationDays, String description) {
        if (price < 0) {
            throw new IllegalArgumentException("가격은 0원 이상으로 설정");
        }
        if (durationDays <= 0) {
            throw new IllegalArgumentException("이용 기간은 1일 이상으로 설정");
        }
        this.planType = planType;
        this.name = name;
        this.price = price;
        this.durationDays = durationDays;
        this.description = description;
        this.active = true;
    }

    // 구독 시작 시각을 받아 만료 시각을 계산 (결제 성공 -> 구독 등록)
    public LocalDateTime calculateEndAt(LocalDateTime startAt) {
        return startAt.plusDays(durationDays);
    }
}
