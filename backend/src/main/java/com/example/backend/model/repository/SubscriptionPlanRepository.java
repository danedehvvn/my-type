package com.example.backend.model.repository;

import com.example.backend.model.enums.PlanType;
import com.example.backend.model.entity.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    // 메서드 이름으로 쿼리 만들기
    List<SubscriptionPlan> findAllByActiveTrue();

    // 판매 중인 상품 구분
    List<SubscriptionPlan> findAllByPlanTypeAndActiveTrue(PlanType planType);

}
