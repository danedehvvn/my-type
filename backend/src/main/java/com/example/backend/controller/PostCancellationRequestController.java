package com.example.backend.controller;

import com.example.backend.model.dto.post.PostCancellationRequestDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.PostCancellationRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class PostCancellationRequestController {

    private final PostCancellationRequestService cancellationService;
    public record ReasonRequest(String reason) {}

    // 확정 모임 취소 신청
    @PostMapping("/api/posts/{postId}/cancellation-requests")
    public ApiResponse<PostCancellationRequestDto> request(@PathVariable Long postId,
            @AuthenticationPrincipal Long memberId, @RequestBody ReasonRequest request) {
        return ApiResponse.success(
                "모임 취소 신청 성공", cancellationService.requestCancellation(postId, memberId, request.reason()));
    }

    // 나의 최근 취소 신청 조회
    @GetMapping("/api/posts/{postId}/cancellation-requests")
    public ApiResponse<PostCancellationRequestDto> getLatest(
            @PathVariable Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        return ApiResponse.success(
                "취소 신청 조회 성공",
                cancellationService.getLatestRequest(postId, memberId));
    }

    // 관리자 취소 신청 목록
    @GetMapping("/api/admin/post-cancellation-requests")
    public ApiResponse<Page<PostCancellationRequestDto>> getRequests(
            @AuthenticationPrincipal Long adminId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(
                "취소 신청 목록 조회 성공", cancellationService.getRequests(adminId, page, size)
        );
    }

    // 관리자 승인
    @PatchMapping("/api/admin/post-cancellation-requests/{requestId}/approve")
    public ApiResponse<PostCancellationRequestDto> approve(
            @PathVariable Long requestId,
            @AuthenticationPrincipal Long adminId
    ) {
        return ApiResponse.success(
                "모임 취소 승인 성공", cancellationService.approve(requestId, adminId)
        );
    }

    // 관리자 거절
    @PatchMapping("/api/admin/post-cancellation-requests/{requestId}/reject")
    public ApiResponse<PostCancellationRequestDto> reject(
            @PathVariable Long requestId,
            @AuthenticationPrincipal Long adminId,
            @RequestBody ReasonRequest request
    ) {
        return ApiResponse.success(
                "모임 취소 거절 성공",
                cancellationService.reject(requestId, adminId, request.reason())
        );
    }
}