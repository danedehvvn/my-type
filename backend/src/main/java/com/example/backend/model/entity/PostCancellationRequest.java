package com.example.backend.model.entity;

import com.example.backend.model.enums.PostCancellationStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "post_cancellation_requests")
public class PostCancellationRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long id;

    // 취소 대상 게시글
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false, updatable = false)
    private Post post;

    // 취소 신청자
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false, updatable = false)
    private Member requester;

    // 취소 신청 사유
    @Column(nullable = false, length = 500, updatable = false)
    private String reason;

    // 취소 신청 상태
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PostCancellationStatus status;

    // 신청을 검토한 관리자
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private Member reviewer;

    // 관리자 검토 사유
    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    public PostCancellationRequest(
            Post post,
            Member requester,
            String reason
    ) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new IllegalArgumentException(
                    "취소 사유는 1~500자여야 합니다."
            );
        }

        this.post = post;
        this.requester = requester;
        this.reason = reason;
        this.status = PostCancellationStatus.PENDING;
        this.requestedAt = LocalDateTime.now();
    }

    // 취소 승인
    public void approve(Member reviewer) {
        validatePending();

        this.status = PostCancellationStatus.APPROVED;
        this.reviewer = reviewer;
        this.decidedAt = LocalDateTime.now();
    }

    // 취소 거절
    public void reject(Member reviewer, String reviewReason) {
        validatePending();

        if (reviewReason == null
                || reviewReason.isBlank()
                || reviewReason.length() > 500) {
            throw new IllegalArgumentException(
                    "거절 사유는 1~500자여야 합니다."
            );
        }

        this.status = PostCancellationStatus.REJECTED;
        this.reviewer = reviewer;
        this.reviewReason = reviewReason;
        this.decidedAt = LocalDateTime.now();
    }

    // 이미 처리된 신청의 중복 승인 및 거절 방지
    private void validatePending() {
        if (this.status != PostCancellationStatus.PENDING) {
            throw new IllegalStateException(
                    "이미 처리된 취소 신청입니다."
            );
        }
    }
}