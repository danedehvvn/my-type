package com.example.backend.model.repository;

import com.example.backend.model.dto.verification.PhotoVerificationDto;
import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VerificationRepository extends JpaRepository<Verification, Long> {

    // 회원당 인증 종류별로 한 줄 (UNIQUE)
    Optional<Verification> findByMember_IdAndVerifyType(Long memberId, VerifyType verifyType);

    // 회원이 마친 인증 중 필요한 종류만
    List<Verification> findByMember_IdAndVerifyTypeInAndStatus(Long memberId,
                                                               List<VerifyType> verifyTypes,
                                                               VerificationStatus status);

    List<Verification> findByMember_IdInAndVerifyTypeInAndStatus(Collection<Long> memberIds,
                                                                 Collection<VerifyType> verifyTypes,
                                                                 VerificationStatus status);

    long countByVerifyTypeAndStatus(VerifyType verifyType, VerificationStatus status);

    // 확인을 기다리는 사진 인증 신청 (오래된 순)
    @Query("""
                SELECT new 
                        com.example.backend.model.dto.verification.PhotoVerificationDto(
                                v.id, m.id, m.nickname, p.representativeImageId, v.updatedAt)
                                        FROM Verification v
                                        JOIN v.member m
                                        JOIN Profile p ON p.member = m
                                        WHERE v.verifyType = PHOTO AND v.status = PENDING
                                        ORDER BY v.updatedAt, v.id                                                        
            """)
    List<PhotoVerificationDto> findPendingPhotos();

    // 인증 신청자의 회원 ID 조회
    @Query("""
        SELECT v.member.id FROM Verification v
        WHERE v.id = :verificationId
        """)
    Optional<Long> findOwnerId(
            @Param("verificationId") Long verificationId
    );

    // 인증 내역 조회 및 쓰기 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT v FROM Verification v
        WHERE v.id = :verificationId
        """)
    Optional<Verification> findByIdForUpdate(
            @Param("verificationId") Long verificationId
    );
}
