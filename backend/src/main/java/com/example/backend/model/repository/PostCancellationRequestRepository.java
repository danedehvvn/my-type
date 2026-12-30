package com.example.backend.model.repository;

import com.example.backend.model.entity.PostCancellationRequest;
import com.example.backend.model.enums.PostCancellationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;

public interface PostCancellationRequestRepository
        extends JpaRepository<PostCancellationRequest, Long> {

    // 동일 게시글의 검토 대기 중인 취소 신청 확인
    boolean existsByPost_IdAndStatus(
            Long postId,
            PostCancellationStatus status
    );

    long countByStatus(PostCancellationStatus status);

    // 게시글의 가장 최근 취소 신청 조회
    Optional<PostCancellationRequest> findFirstByPost_IdOrderByIdDesc(
            Long postId
    );

    // 관리자 취소 신청 목록 조회
    @EntityGraph(attributePaths = {"post", "requester"})
    Page<PostCancellationRequest> findAllByOrderByIdDesc(
            Pageable pageable
    );

    // 취소 신청에 연결된 게시글 ID 조회
    @Query("""
            SELECT r.post.id
            FROM PostCancellationRequest r
            WHERE r.id = :requestId
            """)
    Optional<Long> findPostIdById(
            @Param("requestId") Long requestId
    );

    // 동시 승인 및 거절 방지를 위한 잠금 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM PostCancellationRequest r
            WHERE r.id = :requestId
            """)
    Optional<PostCancellationRequest> findByIdForUpdate(
            @Param("requestId") Long requestId
    );
}