package com.example.backend.controller;

import com.example.backend.model.dto.SubscriptionResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.SubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {
    private final SubscriptionService subscriptionService;

    @GetMapping("/me")
    public ApiResponse<List<SubscriptionResponseDto>> findMine(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success("내 구독 조회 성공", subscriptionService.findMyActiveSubscriptions(memberId));
    }

    // 여성 회원 Basic 평생 무료
    @PostMapping("/basic/free")
    public ResponseEntity<ApiResponse<SubscriptionResponseDto>> startFreeBasic(
            @AuthenticationPrincipal Long memberId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Basic 무료 이용 시작", subscriptionService.startFreeBasic(memberId)));
    }
}
