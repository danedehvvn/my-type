package com.example.backend.model.entity;

import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Builder;
import java.time.LocalDateTime;
import java.util.Objects;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "posts")
public class Post {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "post_id")
    private Long id;
    // 게시글 작성자는 최초 등록 이후 변경불가
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, updatable = false)
    private Member member;

    // 최초 선택한 매칭 유형은 변경할 수 없다.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20, name = "match_type", updatable = false)
    private MatchType matchType;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(nullable = true, length = 20, name = "meeting_purpose")
    private String meetingPurpose;

    @Column(nullable = false, length = 50)
    private String region;

    @Column(nullable = true, length = 100)
    private String place;

    @Column(nullable = false, name = "meet_at")
    private LocalDateTime meetAt;

    @Column(nullable = false, name = "male_capacity")
    private byte maleCapacity;

    @Column(nullable = false, name = "female_capacity")
    private byte femaleCapacity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private PostStatus status = PostStatus.RECRUITING;

    @Column(nullable = false)
    private int fee = 0;

    // 동시 조회 시 조회수가 누락되는것을 방지하기위해 별도의 증가 쿼리로 관리
    @Column(nullable = false, name = "view_count", updatable = false)
    private int viewCount = 0;

    @Column(nullable = false, name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false, name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(nullable = true, name = "deleted_at")
    private LocalDateTime deletedAt;

    private static final int REOPEN_LIMIT_HOURS = 1;
    private static final int MAX_CONTENT_LENGTH = 2000;

    public static final int MIN_CAPACITY = 1;
    public static final int MAX_CAPACITY = 10;

    @Builder
    public Post(Member member, MatchType matchType, String title, String content, String meetingPurpose, String region,
                String place, LocalDateTime meetAt, byte maleCapacity, byte femaleCapacity, int fee) {
        if (member == null) {
            throw new IllegalArgumentException("작성자가 필요합니다.");
        }
        if (matchType == null) {
            throw new IllegalArgumentException("유효한 매칭 유형을 선택해야 합니다.");
        }
        validatePost(title, content, meetingPurpose, region, place,
                meetAt, maleCapacity, femaleCapacity, fee);

        this.member = member;
        this.matchType = matchType;
        this.title = title;
        this.content = content;
        this.meetingPurpose = meetingPurpose;
        this.region = region;
        this.place = place;
        this.meetAt = meetAt;
        this.maleCapacity = maleCapacity;
        this.femaleCapacity = femaleCapacity;
        this.fee = fee;
    }

    public void updatePost(String title, String content, String meetingPurpose,
                           String region, String place, LocalDateTime meetAt, byte maleCapacity, byte femaleCapacity, int fee) {

        if (this.deletedAt != null) {
            throw new IllegalStateException("삭제된 게시글은 수정할 수 없습니다.");
        }
        if (this.status != PostStatus.RECRUITING) {
            throw new IllegalStateException("모집 중인 게시글만 수정할 수 있습니다.");
        }
        validatePost(title, content, meetingPurpose, region, place,
                meetAt, maleCapacity, femaleCapacity, fee);

        // 실제 게시글 내용이 변경된 경우에만 수정 시간을 갱신한다.
        boolean changed =
                !Objects.equals(this.title, title)
                        || !Objects.equals(this.content, content)
                        || !Objects.equals(this.meetingPurpose, meetingPurpose)
                        || !Objects.equals(this.region, region)
                        || !Objects.equals(this.place, place)
                        || !Objects.equals(this.meetAt, meetAt)
                        || this.maleCapacity != maleCapacity
                        || this.femaleCapacity != femaleCapacity
                        || this.fee != fee;

        if (changed) {
            this.title = title;
            this.content = content;
            this.meetingPurpose = meetingPurpose;
            this.region = region;
            this.place = place;
            this.meetAt = meetAt;
            this.maleCapacity = maleCapacity;
            this.femaleCapacity = femaleCapacity;
            this.fee = fee;
            this.updatedAt = LocalDateTime.now();
        }

    }

    // 이미지 변경용 메서드
    public void changeImage(String imageUrl) {

        if (this.deletedAt != null) {
            throw new IllegalStateException(
                    "삭제된 게시글은 수정할 수 없습니다."
            );
        }

        if (this.status != PostStatus.RECRUITING) {
            throw new IllegalStateException(
                    "모집 중인 게시글만 수정할 수 있습니다."
            );
        }

        if (!Objects.equals(this.imageUrl, imageUrl)) {
            this.imageUrl = imageUrl;
            this.updatedAt = LocalDateTime.now();
        }
    }

    // 모집 마감은 신규 참여 신청을 제한하기 위한 상태 변경이다.
    public void closePost() {

        if (this.deletedAt != null) {
            throw new IllegalStateException("삭제된 게시글은 모집을 마감할 수 없습니다.");
        }

        if (this.status != PostStatus.RECRUITING) {
            throw new IllegalStateException("모집 중인 게시글만 마감할 수 있습니다.");
        }

        // 모임 시간까지 마감하지 않은 글은 자동 취소 대상이므로 마감할 수 없다
        if (!this.meetAt.isAfter(LocalDateTime.now())) {
            throw new IllegalStateException("모임 시간이 지나 모집을 마감할 수 없습니다.");
        }

        this.status = PostStatus.CLOSED;
        this.closedAt = LocalDateTime.now();
        this.updatedAt = this.closedAt;
    }

    // 모집 재개 시 이전 마감 시간을 초기화한다.
    public void reopenPost() {

        if (this.deletedAt != null) {
            throw new IllegalStateException(
                    "삭제된 게시글은 모집을 재개할 수 없습니다."
            );
        }

        if (this.status != PostStatus.CLOSED) {
            throw new IllegalStateException(
                    "모집 마감된 게시글만 재개할 수 있습니다."
            );
        }

        LocalDateTime now = LocalDateTime.now();

        if (!this.meetAt.isAfter(now)) {
            throw new IllegalStateException(
                    "모임 시간이 지나 모집을 재개할 수 없습니다."
            );
        }

        if (this.closedAt == null || !now.isBefore(
                this.closedAt.plusHours(REOPEN_LIMIT_HOURS))) {
            throw new IllegalStateException(
                    "모집 마감 후 1시간이 지나 모집을 재개할 수 없습니다."
            );
        }

        this.status = PostStatus.RECRUITING;
        this.closedAt = null;
        this.updatedAt = now;
    }

    // 모집 취소는 만남 자체를 취소하는 상태 변경이다.
    public void cancelPost() {

        if (this.deletedAt != null) {
            throw new IllegalStateException("삭제된 게시글은 모집을 취소할 수 없습니다.");
        }

        if (this.status == PostStatus.CANCELLED) {
            throw new IllegalStateException("이미 취소된 게시글입니다.");
        }

        this.status = PostStatus.CANCELLED;
        this.updatedAt = LocalDateTime.now();
    }

    // 댓글, 참여 내역 등 관련 데이터의 이력을 보존하기 위해 논리 삭제한다.
    public void deletePost() {
        if (this.deletedAt == null) {
            this.deletedAt = LocalDateTime.now();
            this.updatedAt = this.deletedAt;
            this.imageUrl = null;
        }
    }

    // 최초 저장 시 작성 시간과 수정 시간을 동일하게 초기화한다.
    @PrePersist
    private void initializeTime() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    // 게시글 생성과 수정에 동일한 검증 규칙을 적용한다.
    private void validatePost(String title, String content, String meetingPurpose, String region, String place,
                              LocalDateTime meetAt, byte maleCapacity, byte femaleCapacity, int fee) {

        if (title == null || title.isBlank() || title.length() > 100) {
            throw new IllegalArgumentException("게시글 제목은 1~100자여야 합니다.");
        }

        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("게시글 내용을 입력해야 합니다.");
        }

        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException(
                    "게시글 내용은 2000자 이하여야 합니다."
            );
        }

        if (meetingPurpose != null && meetingPurpose.length() > 20) {
            throw new IllegalArgumentException("모임 목적은 20자 이하여야 합니다.");
        }

        if (region == null || region.isBlank() || region.length() > 50) {
            throw new IllegalArgumentException("유효한 지역을 입력해야 합니다.");
        }

        if (place != null && place.length() > 100) {
            throw new IllegalArgumentException("모임 장소는 100자 이하여야 합니다.");
        }

        if (meetAt == null) {
            throw new IllegalArgumentException(
                    "모임 일시를 입력해야 합니다."
            );
        }

        if (!meetAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "모임 일시는 현재 시간 이후여야 합니다."
            );
        }

        if (maleCapacity < MIN_CAPACITY || maleCapacity > MAX_CAPACITY
                || femaleCapacity < MIN_CAPACITY || femaleCapacity > MAX_CAPACITY) {

            throw new IllegalArgumentException(
                    "모집 인원은 성별마다 1~10명이어야 합니다."
            );
        }

        if (fee < 0) {
            throw new IllegalArgumentException("참가비는 음수일 수 없습니다.");
        }
    }
}
