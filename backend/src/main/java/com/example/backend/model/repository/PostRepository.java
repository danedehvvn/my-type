package com.example.backend.model.repository;
import com.example.backend.model.entity.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.backend.model.dto.post.PostListQueryDto;
import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;


public interface PostRepository extends JpaRepository<Post, Long> {

    // 삭제되지 않은 게시글 상세 조회
    Optional<Post> findByIdAndDeletedAtIsNull(Long id);

    long countByMember_IdAndDeletedAtIsNull(Long memberId);

    long countByDeletedAtIsNull();

    // 동시 조회 시 조회수 누락을 방지하기 위한 원자적 증가
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Post p
        SET p.viewCount = p.viewCount + 1
        WHERE p.id = :id
        AND p.deletedAt IS NULL
        """)
    int increaseViewCount(@Param("id") Long id);

    // 참여 수락 및 모집 정원 변경 시 동시성 제어를 위한 게시글 잠금 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT p FROM Post p
    WHERE p.id = :postId
    AND p.deletedAt IS NULL
    """)
    Optional<Post> findByIdForUpdate(@Param("postId") Long postId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT p FROM Post p
    WHERE p.member.id = :memberId
    AND p.deletedAt IS NULL
    ORDER BY p.id
    """)
    List<Post> findAllByMemberIdForUpdate(@Param("memberId") Long memberId);

    // 모임 시간이 지났는데 아직 모집 중인 게시글 번호 (자동 취소용)
    @Query("""
    SELECT p.id FROM Post p
    WHERE p.status = :status
    AND p.meetAt <= :now
    AND p.deletedAt IS NULL
    ORDER BY p.id
    """)
    List<Long> findExpiredPostIds(@Param("status") PostStatus status, @Param("now") LocalDateTime now);

    // 게시글 목록 DTO Projection 조회
    // viewerId 가 차단했거나 viewerId 를 차단한 회원의 글은 제외한다 (비로그인은 null 이라 아무것도 제외되지 않음)
    @Query(
            value = """
        SELECT new com.example.backend.model.dto.post.PostListQueryDto(
            p.id,
            m.id,
            m.nickname,
            p.matchType,
            p.title,
            p.region,
            p.meetAt,
            p.maleCapacity,
            p.femaleCapacity,
            p.status,
            p.fee,
            p.viewCount,
            p.createdAt,
            p.closedAt,
            p.imageUrl
        )
        FROM Post p
        JOIN p.member m
        WHERE p.deletedAt IS NULL
        AND (:authorId IS NULL OR m.id = :authorId)
        AND (:matchType IS NULL OR p.matchType = :matchType)
        AND (:status IS NULL OR p.status = :status)
        AND (:region IS NULL OR p.region = :region)
        AND (:category IS NULL OR p.meetingPurpose = :category)
        AND (:meetFrom IS NULL OR p.meetAt >= :meetFrom)
        AND (:meetTo IS NULL OR p.meetAt < :meetTo)
        AND (:keyword IS NULL
            OR p.title LIKE CONCAT('%', :keyword, '%')
            OR p.content LIKE CONCAT('%', :keyword, '%'))
        AND NOT EXISTS (
            SELECT 1 FROM Block b
            WHERE (b.blocker.id = :viewerId AND b.blockedUser.id = m.id)
               OR (b.blocker.id = m.id AND b.blockedUser.id = :viewerId))
        """,
            countQuery = """
                    SELECT COUNT(p)
                    FROM Post p
                    JOIN p.member m
                    WHERE p.deletedAt IS NULL
                    AND (:authorId IS NULL OR m.id = :authorId)
                    AND (:matchType IS NULL OR p.matchType = :matchType)
                    AND (:status IS NULL OR p.status = :status)
                    AND (:region IS NULL OR p.region = :region)
                    AND (:category IS NULL OR p.meetingPurpose = :category)
                    AND (:meetFrom IS NULL OR p.meetAt >= :meetFrom)
                    AND (:meetTo IS NULL OR p.meetAt < :meetTo)
                    AND (:keyword IS NULL
                        OR p.title LIKE CONCAT('%', :keyword, '%')
                        OR p.content LIKE CONCAT('%', :keyword, '%'))
                    AND NOT EXISTS (
                        SELECT 1 FROM Block b
                        WHERE (b.blocker.id = :viewerId AND b.blockedUser.id = m.id)
                           OR (b.blocker.id = m.id AND b.blockedUser.id = :viewerId))
                    """
    )
    Page<PostListQueryDto> searchPostList(
            @Param("matchType") MatchType matchType,
            @Param("status") PostStatus status,
            @Param("region") String region,
            @Param("category") String category,
            @Param("meetFrom") LocalDateTime meetFrom,
            @Param("meetTo") LocalDateTime meetTo,
            @Param("keyword") String keyword,
            @Param("viewerId") Long viewerId,
            @Param("authorId") Long authorId,
            Pageable pageable

    );

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
    SELECT p FROM Post p
    WHERE p.id = :postId
    AND p.deletedAt IS NULL
    """)
    Optional<Post> findByIdForShare(
            @Param("postId") Long postId
    );

}