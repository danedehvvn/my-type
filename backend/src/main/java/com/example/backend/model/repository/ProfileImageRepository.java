package com.example.backend.model.repository;

import com.example.backend.model.entity.ProfileImage;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProfileImageRepository
        extends JpaRepository<ProfileImage, Long> {

    // 회원의 전체 사진 개수 조회
    long countByMember_Id(Long memberId);

    // 회원의 사진을 등록 순서대로 조회
    List<ProfileImage> findAllByMember_IdOrderByCreatedAtAscIdAsc(
            Long memberId
    );

    // 사진 ID 및 소유 회원 확인
    Optional<ProfileImage> findByIdAndMember_Id(
            Long imageId,
            Long memberId
    );

    // 회원 탈퇴 시 현재 등록된 사진 전체를 잠금 조회
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT i FROM ProfileImage i
        WHERE i.member.id = :memberId
        ORDER BY i.createdAt ASC, i.id ASC
        """)
    List<ProfileImage> findAllByMemberIdForUpdate(
            @Param("memberId") Long memberId
    );
}