package com.example.backend.controller;

import com.example.backend.model.dto.MatchDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.MatchService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/posts/{postId}/matches")
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<MatchDto>>> findAllMatchableMembers(@PathVariable Long postId,
                                                                               @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("매칭 상대 조회 성공",
                matchService.findAllMatchable(postId, memberId)));
    }

    // 매칭 요청. 상대가 먼저 요청했다면 수락이 되어 바로 성사된다
    @PostMapping("/{partnerId}")
    public ResponseEntity<ApiResponse<MatchDto>> request(@PathVariable Long postId,
                                                         @PathVariable Long partnerId,
                                                         @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("매칭 요청 성공",
                matchService.request(postId, memberId, partnerId)));
    }

    // 상대에게 받은 요청 거절
    @PatchMapping("/{partnerId}/reject")
    public ResponseEntity<ApiResponse<MatchDto>> reject(@PathVariable Long postId,
                                                        @PathVariable Long partnerId,
                                                        @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("매칭 거절 성공",
                matchService.reject(postId, memberId, partnerId)));
    }
}
