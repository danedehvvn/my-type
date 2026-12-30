package com.example.backend.model.repository;

import com.example.backend.model.entity.Subscription;
import com.example.backend.model.enums.PlanType;
import com.example.backend.model.enums.SubscriptionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    // 회원이 이용하는 상품 종류 확인
    boolean existsByMember_IdAndPlan_PlanTypeInAndStatusAndEndAtAfter(
            Long memberId, Collection<PlanType> planTypes, SubscriptionStatus status, LocalDateTime now);

    // 구독 정보 불러오기
    @EntityGraph(attributePaths = "plan")
    List<Subscription> findAllByMember_IdAndStatusAndEndAtAfterOrderByEndAtAsc(
            Long memberId, SubscriptionStatus status, LocalDateTime now);

    // 기간이 지난 구독을 EXPIRED로 변경
    // 수정 후 변경 자동 저장되도록 flush 처리(
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Subscription s " + "SET s.status = :expired, s.updatedAt = :now " + "WHERE s.status = :active AND s.endAt <= :now")
    int expireOverdue(@Param("active") SubscriptionStatus active,
                      @Param("expired") SubscriptionStatus expired,
                      @Param("now") LocalDateTime now);
}
