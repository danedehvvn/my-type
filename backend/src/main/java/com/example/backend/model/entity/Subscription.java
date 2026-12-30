package com.example.backend.model.entity;

import com.example.backend.model.enums.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "subscriptions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "subscription_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false) // 나중에 구독은 1개만 가질 수 있는 것으로 수정(논의 필요)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private SubscriptionPlan plan;

    @Column(name = "start_at", nullable = false)        // 날짜 시작
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)          // 날짜 종료
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SubscriptionStatus status;

    @Column(name = "auto_Renew", nullable = false)
    private boolean autoRenew;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // 구독 시작
    public Subscription(Member member, SubscriptionPlan plan, LocalDateTime startAt) {
        this.member = member;
        this.plan = plan;
        this.startAt = startAt;
        this.endAt = plan.calculateEndAt(startAt);
        this.status = SubscriptionStatus.ACTIVE;
        this.autoRenew = false;
    }

    // 상태, 만료 시간 확인
    public boolean isActiveAt(LocalDateTime now) {
        return status == SubscriptionStatus.ACTIVE && endAt.isAfter(now);
    }

    // 만료 처리(스케쥴러)
    public void expire() {
        this.status = SubscriptionStatus.EXPIRED;
    }

    // 평생 이용의 종료일 설정(9999)
    private static final LocalDateTime LIFETIME_END = LocalDateTime.of(9999, 12, 31, 23, 59, 59);

    // 평생 구독 시작(여성 전용)
    public static Subscription lifetime(Member member, SubscriptionPlan plan, LocalDateTime startAt) {
        Subscription subscription = new Subscription(member, plan, startAt);
        subscription.endAt = LIFETIME_END;
        return subscription;
    }



}
