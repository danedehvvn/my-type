package com.example.backend.model.repository;

import com.example.backend.model.entity.Block;
import com.example.backend.model.enums.BlockType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BlockRepository extends JpaRepository<Block, Long> {

    // 차단 여부 확인
    boolean existsByBlocker_IdAndBlockedUser_Id(Long blockerId, Long blockedId);

    // 차단 해제할 행 찾기
    Optional<Block> findByBlocker_IdAndBlockedUser_Id(Long blockerId, Long blockedId);

    // 내 차단 목록 (blockedUser 를 fetch join 해서 닉네임 조회 시 N+1 방지)
    @EntityGraph(attributePaths = "blockedUser")
    List<Block> findAllByBlocker_IdOrderByCreatedAtDescIdDesc(Long blockerId);

    // 유형별 차단 인원 (지인 차단 인원 표시용)
    int countByBlocker_IdAndBlockType(Long blockerId, BlockType blockType);

    // 유형별 차단 전체 해제 (지인 차단 해제용)
    void deleteByBlocker_IdAndBlockType(Long blockerId, BlockType blockType);

    // 내가 차단한 회원 번호들
    @Query("SELECT b.blockedUser.id FROM Block b WHERE b.blocker.id = :blockerId")
    Set<Long> findBlockedIds(@Param("blockerId") Long blockerId);

    // 이 회원을 차단한 회원 번호들
    @Query("SELECT b.blocker.id FROM Block b WHERE b.blockedUser.id = :blockedId")
    Set<Long> findBlockerIds(@Param("blockedId") Long blockedId);

    // 두 회원 사이의 양방향 차단 관계 확인
    @Query("""
        SELECT CASE WHEN COUNT(b) > 0
            THEN true ELSE false END
        FROM Block b
        WHERE (b.blocker.id = :firstMemberId
            AND b.blockedUser.id = :secondMemberId)
        OR (b.blocker.id = :secondMemberId
            AND b.blockedUser.id = :firstMemberId)
        """)
    boolean existsBetweenMembers(
            @Param("firstMemberId") Long firstMemberId,
            @Param("secondMemberId") Long secondMemberId
    );

    // 나를 차단했거나 내가 차단한 회원 ID 목록 조회
    @Query("""
        SELECT DISTINCT
            CASE WHEN b.blocker.id = :memberId
                THEN b.blockedUser.id
                ELSE b.blocker.id
            END
        FROM Block b
        WHERE b.blocker.id = :memberId
           OR b.blockedUser.id = :memberId
        """)
    Set<Long> findRelatedBlockedIds(
            @Param("memberId") Long memberId
    );
}
