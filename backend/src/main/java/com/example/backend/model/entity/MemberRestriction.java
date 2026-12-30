package com.example.backend.model.entity;


import com.example.backend.model.enums.RestrictionType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "member_restrictions")
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MemberRestriction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "restriction_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "restriction_type", nullable = false)
    private RestrictionType restrictionType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id")
    private Report report;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id", nullable = false)
    private Member admin;

    @Column(name = "reason", nullable = false, length = 300)
    private String reason;

    @Builder.Default
    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt = LocalDateTime.now();

    @Column(name = "end_at")
    private LocalDateTime endAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "lifted_at")
    private LocalDateTime liftedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lifted_by")
    private Member liftedBy;

    @Column(name = "lift_reason", length = 300)
    private String liftReason;

    public void lift(Member admin, String reason, LocalDateTime now) {
        this.liftedAt = now;
        this.liftedBy = admin;
        this.liftReason = reason;
        this.endAt = now;
    }

    public boolean isActiveAt(LocalDateTime now) {
        return !startAt.isAfter(now) && endAt != null && endAt.isAfter(now);
    }

}
