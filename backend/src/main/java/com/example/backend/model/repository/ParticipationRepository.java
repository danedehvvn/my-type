package com.example.backend.model.repository;

import com.example.backend.model.entity.Participation;
import com.example.backend.model.enums.ParticipationStatus;
import com.example.backend.model.enums.PostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ParticipationRepository extends JpaRepository<Participation, Long> {
    // 이 회원이 이 게시글에 신청한 적이 있는지
    Optional<Participation> findByPost_IdAndMember_Id(Long postId, Long memberId);

    // 신정자 목록 (주선자 제외, 먼저 신청한 순서)
    @EntityGraph(attributePaths = "member")
    List<Participation> findByPost_IdAndHostFalseOrderByCreatedAtAsc(Long postId);

    // 주선자를 제외한 참여 신청 이력 존재 여부 확인
    boolean existsByPost_IdAndHostFalse(Long postId);

    // 주선자를 제외하고 해당 상태의 참여자가 있는지 확인
    boolean existsByPost_IdAndHostFalseAndStatus(Long postId, ParticipationStatus status);

    // 신청자 목록을 상태별로 (대기 / 수락 / 거절 / 취소)
    @EntityGraph(attributePaths = "member")
    List<Participation> findByPost_IdAndHostFalseAndStatusOrderByCreatedAtAsc(Long postId, ParticipationStatus status);

    // 이 게시글에서 해당 성별이 몇 명 수락했는지 (정원 확인용, 주선자 제외)
    long countByPost_IdAndHostFalseAndStatusAndMember_Gender(Long postId, ParticipationStatus status, String gender);

    // 자동 거절 대상 게시글 ID 조회
    @Query("""
            SELECT DISTINCT p.post.id
            FROM Participation p
            WHERE p.host = false
              AND p.status = :status
              AND p.post.status = :postStatus
              AND p.post.closedAt <= :closedAt
              AND p.post.deletedAt IS NULL
            ORDER BY p.post.id
            """)
    List<Long> findExpiredPostIds(@Param("status") ParticipationStatus status,@Param("postStatus") PostStatus postStatus,
            @Param("closedAt") LocalDateTime closedAt
    );



    // 이 회원의 신청 중 해당 상태인 것들 (회원 탈퇴 시 취소용)
    List<Participation> findByMember_IdAndStatusIn(Long memberId, List<ParticipationStatus> statuses);

    // 수락 결과가 확정됐는데 아직 채팅방이 없는 게시글 번호 (수락된 사람이 없으면 빠진다)
    @Query("""
            SELECT DISTINCT p.post.id FROM Participation p
            WHERE p.host = false
            AND p.status = :status
            AND p.post.status = :postStatus
            AND p.post.closedAt <= :closedAt
            AND p.post.deletedAt IS NULL 
            AND NOT EXISTS (SELECT 1 FROM ChatRoom c where c.post = p.post)
            """)
    List<Long> findPostIdsWithoutChatRoom(@Param("status") ParticipationStatus status,
                                          @Param("postStatus") PostStatus postStatus,
                                          @Param("closedAt") LocalDateTime closedAt);

    // 내 신청 목록 (최근 신청 순)
    List<Participation> findByMember_IdAndHostFalseOrderByCreatedAtDesc(Long memberId);

    @Query("""
            SELECT COUNT(p) FROM Participation p
            WHERE p.member.id = :memberId AND p.host = FALSE AND p.status = ACCEPTED
            AND p.post.matchType = MEETING AND p.post.status <> CANCELLED AND p.post.deletedAt IS NULL
            AND p.post.meetAt <= :now
            """)
    long countAttendedMeetings(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

    // 중복 결제 방지
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Participation> findWithLockById(Long id);

    // 미구독자 월 신청 횟수 1회 제한
    long countByMember_IdAndHostFalseAndStatusInAndUpdatedAtGreaterThanEqual(
            Long memberId,
            Collection<ParticipationStatus> statuses,
            LocalDateTime monthStart);

    // 시간 범위 내에서 평가 요청을 보내지 않은 참여자 탐색
    @Query("""
            SELECT p FROM Participation p
            JOIN FETCH p.member m JOIN FETCH p.post post
            WHERE p.host = FALSE AND p.status = ACCEPTED AND m.status = ACTIVE
            AND post.matchType = MEETING AND post.status <> CANCELLED AND post.deletedAt IS NULL
            AND post.meetAt > :from AND post.meetAt <= :to
            AND NOT EXISTS (SELECT 1 FROM HostRating r WHERE r.post = post AND r.rater = m)
            AND NOT EXISTS (SELECT 1 FROM Notification n
                            WHERE n.receiver = m AND n.notificationType = RATING_REQUEST
                            AND n.targetType = POST AND n.targetId = post.id)
            """)
    List<Participation> findRatingRequestTargets(LocalDateTime from, LocalDateTime to);

    // 확정 모임 취소 시 참여 내역 잠금 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM Participation p
        WHERE p.post.id = :postId
        ORDER BY p.id
        """)
    List<Participation> findAllForCancellation(@Param("postId") Long postId);
}
