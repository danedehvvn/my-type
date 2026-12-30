package com.example.backend.model.entity;

import com.example.backend.model.enums.PaymentStatus;
import com.example.backend.model.enums.PaymentType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 20)
    private PaymentType paymentType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    @Column(name = "participation_id")
    private Long participationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;

    @Column(name = "order_no", nullable = false, length = 50, unique = true)
    private String orderNo;

    @Column(name = "pg_tid", length = 100, unique = true)
    private String pgTid;

    @Column(name = "amount", nullable = false)
    private int amount;

    @Column(name = "method", length = 20)
    private String method;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    // 정산 완료 처리
    public void markSettled(LocalDateTime settledAt) {
        this.status = PaymentStatus.SETTLED;
        this.settledAt = settledAt;
    }

    public static Payment forSubscription(Member member, SubscriptionPlan plan, String orderNo) {
        Payment payment = new Payment();
        payment.member = member;
        payment.paymentType = PaymentType.SUBSCRIPTION;
        payment.plan = plan;
        payment.orderNo = orderNo;
        payment.amount = plan.getPrice();
        payment.status = PaymentStatus.READY;
        return payment;
    }

    public static Payment forParticipation(Member member, Long participationId, int amount, String orderNo) {
        Payment payment = new Payment();
        payment.member = member;
        payment.paymentType = PaymentType.PARTICIPATION;
        payment.participationId = participationId; // 어느 신청에 대한 결제인지
        payment.orderNo = orderNo;
        payment.amount = amount;
        payment.status = PaymentStatus.READY;
        return payment;
    }

    // 본인 결제 확인
    public boolean isOwnedBy(Long memberId) {
        return member.getId().equals(memberId);
    }

    // 승인 확인(전)
    public boolean isReady() {
        return status == PaymentStatus.READY;
    }

    // 토스에서 승인 완료 처리됐을 때
    public void markPaid(String paymentKey, String method, LocalDateTime paidAt) {
        this.pgTid = paymentKey;
        this.method = method;
        this.status = PaymentStatus.PAID;
        this.paidAt = paidAt;
    }

    // 결제 -> 구독 프로세스
    public void linkSubscription(Subscription subscription) {
        this.subscription = subscription;
    }

    // 환불(승인 완료된 결제)
    public boolean isPaid() {
        return this.status == PaymentStatus.PAID;
    }

    // 환불 완료 처리
    public void markRefunded(LocalDateTime refundedAt) {
        this.status = PaymentStatus.REFUNDED;
        this.refundedAt = refundedAt;
    }
}
