package com.example.backend.controller;

import com.example.backend.model.dto.host.HostApplicationDto;
import com.example.backend.model.dto.host.HostRatingDto;
import com.example.backend.model.dto.host.HostReviewDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.HostService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class HostApiController {

    private final HostService hostService;

    @Autowired
    public HostApiController(HostService hostService) {
        this.hostService = hostService;
    }

    @PostMapping("/hosts")
    public ResponseEntity<ApiResponse<HostApplicationDto>> apply(@AuthenticationPrincipal Long memberId,
                                                   @RequestBody HostApplicationDto request) {
        return ResponseEntity.ok(ApiResponse.success("주선자 신청 성공",
                hostService.apply(memberId, request.introduction())));
    }

    @GetMapping("/hosts/me")
    public ResponseEntity<ApiResponse<HostApplicationDto>> findMine(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("내 신청 조회 성공",
                hostService.findByMemberId(memberId)));
    }

    @PostMapping("/hosts/rate/{postId}")
    public ResponseEntity<ApiResponse<Void>> rateHost(@PathVariable Long postId,
                                                      @AuthenticationPrincipal Long memberId,
                                                      @RequestBody HostRatingDto request) {
        hostService.rateHost(memberId, postId, request);
        return ResponseEntity.ok(ApiResponse.success("주선자 평점 성공", null));
    }

    @GetMapping("/hosts/rate/me")
    public ResponseEntity<ApiResponse<List<Long>>> searchRatedPosts(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("점수 매긴 게시글 조회 성공",
                hostService.findRatedPostIds(memberId)));
    }

    @GetMapping("/hosts/{memberId}/ratings")
    public ResponseEntity<ApiResponse<Page<HostRatingDto>>> findHostRatingsById(@PathVariable Long memberId,
                                                                                @RequestParam(defaultValue = "0") int page,
                                                                                @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ApiResponse.success("주선자 후기 조회 성공",
                hostService.findRatingByRateeId(memberId, page, size)));
    }

    // 관리자 전용 -------------------------------------------------------

    @GetMapping("/admin/hosts")
    public ResponseEntity<ApiResponse<Page<HostReviewDto>>> findAll(@RequestParam(defaultValue = "0") int page,
                                                                         @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ApiResponse.success("전체 신청 탐색 성공",
                hostService.findAll(page, size)));
    }

    @GetMapping("/admin/hosts/{applicationId}")
    public ResponseEntity<ApiResponse<HostReviewDto>> findById(@PathVariable Long applicationId) {
        return ResponseEntity.ok(ApiResponse.success("해당 신청 탐색 성공",
                hostService.findById(applicationId)));
    }

    @PatchMapping("/admin/hosts/{applicationId}/approve")
    public ResponseEntity<ApiResponse<HostReviewDto>> approve(@PathVariable Long applicationId,
                                                                  @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("신청 수락 성공",
                hostService.approve(applicationId, memberId)));
    }

    @PatchMapping("/admin/hosts/{applicationId}/reject")
    public ResponseEntity<ApiResponse<HostReviewDto>> reject(@PathVariable Long applicationId,
                                                                  @AuthenticationPrincipal Long memberId,
                                                                  @RequestBody HostApplicationDto request) {
        return ResponseEntity.ok(ApiResponse.success("신청 거절 성공",
                hostService.reject(applicationId, memberId, request.rejectReason())));
    }
}
