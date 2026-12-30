package com.example.backend.model.entity;

import com.example.backend.model.enums.HostApplicationStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "host_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HostApplication {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "application_id")
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;
    private String introduction;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private HostApplicationStatus status;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    Member reviewer;
    private String rejectReason;
    LocalDateTime reviewedAt;
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public Updater updater() {
        return new Updater(this);
    }

    public static class Updater {
        private final HostApplication application;

        private Updater(HostApplication application) {
            this.application = application;
        }
        public Updater subscription(Subscription subscription) {
            application.subscription = subscription;
            return this;
        }
        public Updater introduction(String introduction) {
            application.introduction = introduction;
            return this;
        }
        public Updater status(HostApplicationStatus status) {
            application.status = status;
            return this;
        }
        public Updater reviewer(Member reviewer) {
            application.reviewer = reviewer;
            return this;
        }
        public Updater rejectReason(String rejectReason) {
            application.rejectReason = rejectReason;
            return this;
        }
        public Updater reviewedAt(LocalDateTime reviewedAt) {
            application.reviewedAt = reviewedAt;
            return this;
        }
    }
}
