package com.example.backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// 프로필 사진 (profile_images 테이블)
@Entity
@Table(name = "profile_images")
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Setter
@ToString
@Builder
public class ProfileImage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "image_id")
    private Long id;

    // 회원 1명이 사진 여러 장을 올린다 (N:1)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    @ToString.Exclude
    private Member member;

    @Column(nullable = false, length = 500)
    private String imageUrl;

    // 기존 스키마 호환용 사진 순서
    // 실제 갤러리 정렬은 등록 시간과 사진 ID를 기준으로 처리
    @Column(nullable = false, columnDefinition = "TINYINT")
    @Builder.Default
    private Integer sortOrder = 0;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
