package com.example.backend.model.repository;

import com.example.backend.model.entity.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

@Repository
public interface ProfileRepository extends JpaRepository<Profile, Long> {
    // 회원의 프로필 (아직 안 만들었을 수 있어서 Optional)
    Optional<Profile> findByMember_Id(Long memberId);

    // 사진 등록, 대표 사진 변경, 삭제 시 동시성 제어
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Profile p
        WHERE p.member.id = :memberId
        """)
    Optional<Profile> findByMemberIdForUpdate(
            @Param("memberId") Long memberId
    );

    // 실제 프로필 이미지 조회 시 읽기 잠금
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
    SELECT p FROM Profile p
    WHERE p.member.id = :memberId
    """)
    Optional<Profile> findByMemberIdForImageRead(
            @Param("memberId") Long memberId
    );
}
