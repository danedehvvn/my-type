package com.example.backend.model.repository;

import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.MemberStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findWithLockById(Long id);

    // 탈퇴와 겹치는 것만 막는 읽기 잠금
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT m FROM Member m WHERE m.id = :id")
    Optional<Member> findByIdForShare(@Param("id") Long id);

    public boolean existsByEmail(String email);

    public boolean existsByNickname(String nickname);

    public boolean existsByPhone(String phone);

    long countByStatus(MemberStatus status);

    long countByCreatedAtGreaterThanEqual(LocalDateTime from);

    public Optional<Member> findByEmail(String email);

    List<Member> findByPhoneIn(Collection<String> phones);

    @Query("select m from Member m")
    public Slice<Member> findAllMembers(PageRequest request);

    Slice<Member> findByEmailContainingOrNicknameContaining(String email, String nickname, Pageable pageable);

    @Query("""
        SELECT m FROM Member m
        WHERE m.role = HOST AND NOT EXISTS (
            SELECT 1 FROM Subscription s
            WHERE s.member = m AND s.plan.planType = HOST
            AND s.status = ACTIVE AND s.endAt > :now
        )
""")
    List<Member> findExpireHosts(LocalDateTime now);

    // 만료 작업과 재결제가 겹치면 조회해 둔 role 이 예전 값일 수 있어 DB 값을 직접 수정
    @Modifying
    @Query("UPDATE Member m SET m.role = HOST WHERE m.id = :memberId AND m.role <> ADMIN")
    void grantHost(Long memberId);

    @Query("""
                    SELECT m FROM Member m
                    WHERE m.status = MemberStatus.ACTIVE
                    AND m.role = :role
                    ORDER BY m.id
            """)
    Slice<Member> findAllByRole(MemberRole role, Pageable pageable);
}
