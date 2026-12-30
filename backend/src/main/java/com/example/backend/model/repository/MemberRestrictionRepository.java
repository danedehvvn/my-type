package com.example.backend.model.repository;

import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.enums.RestrictionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface MemberRestrictionRepository extends JpaRepository<MemberRestriction, Long> {

    @Query("""
            select m from MemberRestriction m
            where m.member.id = :memberId and m.restrictionType = :type
              and m.startAt <= :now and m.endAt > :now
            order by m.endAt desc limit 1
            """)
    public Optional<MemberRestriction> findFinalRestriction(@Param("now") LocalDateTime now,
                                                            @Param("memberId") Long memberId,
                                                            @Param("type") RestrictionType type);

    @Query("""
            select r from MemberRestriction r join fetch r.member m left join fetch r.liftedBy
            where :memberId is null or m.id = :memberId
            order by r.id desc
            """)
    Slice<MemberRestriction> findAllWithMember(@Param("memberId") Long memberId, Pageable pageable);

    @Query("""
            select distinct r.member.id from MemberRestriction r
            where r.member.id in :memberIds and r.restrictionType = :type
              and r.startAt <= :now and r.endAt > :now
            """)
    Set<Long> findActiveMemberIds(@Param("memberIds") Collection<Long> memberIds,
                                  @Param("type") RestrictionType type,
                                  @Param("now") LocalDateTime now);

    @Query("""
            select count(distinct r.member.id) from MemberRestriction r
            where r.member.status = ACTIVE and r.restrictionType = :type
              and r.startAt <= :now and r.endAt > :now
            """)
    long countActiveMembers(@Param("type") RestrictionType type, @Param("now") LocalDateTime now);

    Slice<MemberRestriction> findByMember_IdOrderByIdDesc(Long memberId, Pageable pageable);

    @Query("select r.member.id from MemberRestriction r where r.id = :id")
    Optional<Long> findMemberIdById(@Param("id") Long id);

    List<MemberRestriction> findByMember_IdAndRestrictionTypeAndEndAtAfter(Long memberId, RestrictionType type,
                                                                           LocalDateTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MemberRestriction> findWithLockById(Long id);

    @Query("select count(*) from MemberRestriction m where m.member.id = :memberId and m.restrictionType = :restrictionType")
    Integer countRestrictionByMemberId(@Param(value = "memberId") Long memberId,@Param(value = "restrictionType") RestrictionType restrictionType);
}
