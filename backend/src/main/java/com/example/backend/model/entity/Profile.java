package com.example.backend.model.entity;

import com.example.backend.model.enums.MeetingPurpose;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.DynamicUpdate;


import java.math.BigDecimal;
import java.time.LocalDateTime;

// 프로필 (profiles 테이블)
@Entity
@Table(name = "profiles")
@DynamicUpdate
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Setter
@ToString
@Builder
public class Profile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "profile_id")
    private Long id;

    // 회원 1명당 프로필 1개 (1:1)
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false, unique = true)
    @ToString.Exclude
    private Member member;

    // 대표 프로필 사진 ID, nullable=false 설정하지 않음, 최초 프로필 생성 시점을 고려한 설정
    @Column(name = "representative_image_id")
    private Long representativeImageId;

    @Column(length = 1000)
    private String introduction;

    @Column(length = 50)
    private String job;

    @Column(length = 50)
    private String region;

    @Column(columnDefinition = "SMALLINT")
    private Integer height;

    @Column(length = 4)
    private String mbti;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private MeetingPurpose meetingPurpose;

    // 주선자 평점 평균 (0.0 ~ 5.0)
    @Column(nullable = false, precision = 2, scale = 1)
    @Builder.Default
    private BigDecimal ratingAvg = BigDecimal.ZERO;

    // 받은 평점 수
    @Column(nullable = false)
    @Builder.Default
    private Integer ratingCount = 0;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;



}
