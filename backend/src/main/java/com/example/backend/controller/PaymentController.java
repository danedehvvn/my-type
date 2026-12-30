package com.example.backend.controller;

import com.example.backend.model.dto.SubscriptionResponseDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.payment.*;
import com.example.backend.model.enums.PaymentType;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    // 주문 생성
    @PostMapping("/subscriptions")
    public ResponseEntity<ApiResponse<PaymentOrderResponseDto>> createSubscriptionOrder(
            @AuthenticationPrincipal Long memberId,
            @RequestBody SubscriptionOrderRequestDto request
            ) {
        PaymentOrderResponseDto order = paymentService.createSubscriptionOrder(memberId, request.planId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("주문 생성 성공", order));



    }

    // 결제 승인 + 구독 등록
    @PostMapping("/confirm")
    public ApiResponse<SubscriptionResponseDto> confirm(
            @AuthenticationPrincipal Long memberId,
            @RequestBody PaymentConfirmRequestDto request
            ) {
        return ApiResponse.success("결제 완료", paymentService.confirmSubscription(memberId, request));
    }

    // 결제 내역, 결제 탭, 참가비 탭
    @GetMapping("/me")
    public ApiResponse<List<PaymentHistoryResponseDto>> findMine(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(name = "type", required = false) PaymentType type // null -> 전체
    ) {
        return ApiResponse.success("결제 내역 조회 성공", paymentService.findMyPayments(memberId, type));
    }

    // 참가지 결제 주문 생성
    @PostMapping("/participations")
    public ResponseEntity<ApiResponse<PaymentOrderResponseDto>> createParticipationOrder(
            @AuthenticationPrincipal Long memberId,
            @RequestBody ParticipationOrderRequestDto request
            ) {
        PaymentOrderResponseDto order = paymentService.createParticipationOrder(
                memberId, request.postId(), request.message());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("참가비 주문 생성 성공", order));
    }

    // 참가비 결제 승인 + 신청 완료
    @PostMapping("/participations/confirm")
    public ApiResponse<ParticipationResponseDto> confirmParticipation(
            @AuthenticationPrincipal Long memberId,
            @RequestBody PaymentConfirmRequestDto request
    ) {
        return ApiResponse.success("참가 신청 완료", paymentService.confirmParticipation(memberId, request));
    }

    // 주선자 장선 내역
    @GetMapping("/settlements/me")
    public ApiResponse<HostSettlementResponseDto> findMySettlements(
            @AuthenticationPrincipal Long memberId
    ) {
        return ApiResponse.success("정산 내역 조회 성공", paymentService.findHostSettlements(memberId));
    }
}
