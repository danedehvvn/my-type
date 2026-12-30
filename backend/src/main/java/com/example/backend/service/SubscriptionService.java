package com.example.backend.service;

import com.example.backend.model.dto.SubscriptionResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Subscription;
import com.example.backend.model.entity.SubscriptionPlan;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.PlanType;
import com.example.backend.model.enums.SubscriptionStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.SubscriptionPlanRepository;
import com.example.backend.model.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    // 주선자 상품은 Basic의 혜택을 포함함
    private static final Set<PlanType> MEMBER_PLANS = Set.of(PlanType.BASIC, PlanType.HOST);
    private static final String FEMALE = "FEMALE";
    private final SubscriptionPlanRepository subscriptionPlanRepository;

    public boolean hasMemberBenefits(Long memberId) {
        return subscriptionRepository.existsByMember_IdAndPlan_PlanTypeInAndStatusAndEndAtAfter(
                memberId, MEMBER_PLANS, SubscriptionStatus.ACTIVE, LocalDateTime.now());
    }

    public boolean hasActiveSubscription(Long memberId, PlanType planType) {
        return subscriptionRepository.existsByMember_IdAndPlan_PlanTypeInAndStatusAndEndAtAfter(
                memberId, Set.of(planType), SubscriptionStatus.ACTIVE, LocalDateTime.now());
    }

    // 이용중인 구독 목록 조회
    public List<SubscriptionResponseDto> findMyActiveSubscriptions(Long memberId) {
        return subscriptionRepository.findAllByMember_IdAndStatusAndEndAtAfterOrderByEndAtAsc(
                        memberId, SubscriptionStatus.ACTIVE, LocalDateTime.now())
                .stream()
                .map(SubscriptionResponseDto::from)
                .toList();
    }

    // 구독 일괄 만료 처리
    @Transactional
    public int expireOverdue(LocalDateTime now) {
        // 만료된 주선자 권한 제거
        memberRepository.findExpireHosts(now).forEach(member -> {
            member.updateRole(MemberRole.USER);
            notificationService.notifyHostExpired(member);
        });

        return subscriptionRepository.expireOverdue(
                SubscriptionStatus.ACTIVE, SubscriptionStatus.EXPIRED, now);
    }

    // 무료 대상 확인(여성)
    public boolean isFreeBasicTarget(Long memberId) {
        return memberRepository.findById(memberId)
                .map(member -> FEMALE.equals(member.getGender()))
                .orElse(false);
    }

    // 결제 없이 바로 구독 생성(여성)
    @Transactional
    public SubscriptionResponseDto startFreeBasic(Long memberId) {
        if (!isFreeBasicTarget(memberId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "여성 회원만 Basic 을 무료로 이용할 수 있어요.");
        }
        if (hasActiveSubscription(memberId, PlanType.BASIC)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 Basic 을 이용 중이에요.");
        }
        SubscriptionPlan plan = subscriptionPlanRepository.findAllByPlanTypeAndActiveTrue(PlanType.BASIC)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "판매 중인 Basic 상품이 없어요."));

        Member member = memberRepository.getReferenceById(memberId);
        Subscription subscription = subscriptionRepository.save(
                Subscription.lifetime(member, plan, LocalDateTime.now()));
        return SubscriptionResponseDto.from(subscription);
    }
}
