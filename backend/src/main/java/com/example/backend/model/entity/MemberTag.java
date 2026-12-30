package com.example.backend.model.entity;

import jakarta.persistence.*;
import lombok.*;

// 회원이 고른 태그 (member_tags 테이블)
@Entity
@Table(name = "member_tags")
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Setter
@ToString
@Builder
public class MemberTag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_tag_id")
    private Long id;

    // 회원 1명이 태그 여러 개를 고른다 (N:1)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    @ToString.Exclude
    private Member member;

    // 태그 1개를 회원 여러 명이 고른다 (N:1)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tag_id", nullable = false)
    @ToString.Exclude
    private Tag tag;
}
