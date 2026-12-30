package com.example.backend.controller;

import com.example.backend.model.enums.PlanType;
import com.example.backend.security.ApiResponse;
import com.example.backend.model.dto.SubscriptionPlanResponseDto;
import com.example.backend.service.SubscriptionPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/subscription-plans")
@RequiredArgsConstructor

public class SubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;

    // GET /api/subscription-plans
    // GET /api/subscription-plans?type=HOST
    @GetMapping
    public ApiResponse<List<SubscriptionPlanResponseDto>> findAll(
            @RequestParam(name = "type", required = false) PlanType type // type 파라미터 받아서 자동 변환
    ) {
        List<SubscriptionPlanResponseDto> plans = subscriptionPlanService.findAll(type);
        return ApiResponse.success("구독 상품 목록 조회 성공", plans);
    }
}
