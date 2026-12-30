package com.example.backend.service;

import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.enums.PlanType;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.MemberRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileAccessService {

    private final BlockRepository blockRepository;
    private final MemberRepository memberRepository;
    private final SubscriptionService subscriptionService;

    // 로그인 및 정상 회원 여부 확인
    public void validateActive(Long memberId) {

        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        if (memberRepository.findById(memberId)
                .filter(member ->
                        member.getStatus() == MemberStatus.ACTIVE)
                .isEmpty()) {

            throw notFound();
        }
    }

    // 프로필 조회 권한 및 양방향 차단 확인
    public void validateCanView(Long viewerId, Long ownerId) {

        // 1. 조회하는 회원 확인
        validateActive(viewerId);

        // 2. 본인 프로필은 조회 가능
        if (viewerId.equals(ownerId)) {
            return;
        }

        // 3. 조회 대상 회원 확인
        validateActive(ownerId);

        // 4. 양방향 차단 여부 확인
        if (blockRepository.existsBetweenMembers(
                viewerId, ownerId)) {

            throw notFound();
        }
    }

    // 갤러리 조회 권한 확인
    public boolean canViewGallery(
            Long viewerId,
            Long ownerId
    ) {

        return viewerId.equals(ownerId)

                || subscriptionService.hasActiveSubscription(
                viewerId,
                PlanType.BASIC
        )

                || subscriptionService.hasActiveSubscription(
                viewerId,
                PlanType.HOST
        );
    }

    // 차단 여부를 직접 노출하지 않는 응답
    private ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "존재하지 않는 프로필입니다."
        );
    }
}