package com.example.backend.model.repository;

import com.example.backend.model.entity.PostLike;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    // 해당 회원이 좋아요를 등록했는지 확인
    boolean existsByPost_IdAndMember_Id(
            Long postId,
            Long memberId
    );

    // 게시글의 전체 좋아요 개수 조회
    long countByPost_Id(Long postId);

    // 해당 회원의 좋아요 삭제
    @Modifying(flushAutomatically = true)
    @Query("""
                 DELETE FROM PostLike p1
                             WHERE p1.post.id = :postId
                                         AND p1.member.id = :memberId
            
            
            """)
    int deleteLike(
            @Param("postId") Long postId,
            @Param("memberId") Long memberId
    );

    // 회원 탈퇴 시 해당 회원이 등록한 좋아요 일괄 삭제
    @Modifying(flushAutomatically = true)
    @Query("""
        DELETE FROM PostLike p
        WHERE p.member.id = :memberId
        """)
    int deleteAllByMemberId(@Param("memberId") Long memberId);

    // 게시글별 좋아요 개수 조회 결과
    interface LikeCount {
        Long getPostId();

        long getLikeCount();
    }

    // 게시글 목록의 좋아요 개수를 일괄 조회
    @Query("""
            SELECT p1.post.id AS postId, 
                     COUNT(p1) AS likeCount
            FROM PostLike p1
            WHERE p1.post.id IN :postIds
            GROUP BY p1.post.id
            """)
    List<LikeCount> countByPostIds(
            @Param("postIds") Collection<Long> postIds
    );

    // 현재 회원이 좋아요를 누른 게시글 ID 조회
    @Query("""
            SELECT p1.post.id
            FROM PostLike p1
            WHERE p1.post.id IN :postIds
            AND p1.member.id = :memberId
            
            """)
    List<Long> findLikedPostIds(
            @Param("postIds") Collection<Long> postIds,
            @Param("memberId") Long memberId
    );

    // 단건 게시글 좋아요 집계 결과
    interface LikeSummary {
        long getLikeCount();
        long getMyLikeCount();
    }

    // 전체 좋아요 개수와 본인의 좋아요 여부 동시 조회
    @Query("""
        SELECT COUNT(l) AS likeCount,
               COALESCE(SUM(
                   CASE WHEN l.member.id = :memberId
                   THEN 1 ELSE 0 END
               ), 0) AS myLikeCount
        FROM PostLike l
        WHERE l.post.id = :postId
        """)
    LikeSummary summarize(
            @Param("postId") Long postId,
            @Param("memberId") Long memberId
    );
}
