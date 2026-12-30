package com.example.backend.controller;

import com.example.backend.model.dto.FollowMemberResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.FollowService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/follows")
@RequiredArgsConstructor
public class FollowController {

    private final FollowService followService;

    // 팔로우
    @PostMapping("/{memberId}")
    public ResponseEntity<ApiResponse<Void>> follow(
            @AuthenticationPrincipal Long loginMemberId,    // 팔로우 하는 사람
            @PathVariable Long memberId                     // 팔로우 받는 사람
    ) {
        followService.follow(loginMemberId, memberId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("팔로우 성공", null));
    }

    // 언팔로우
    @DeleteMapping("/{memberId}")
    public ApiResponse<Void> unfollow(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        followService.unfollow(loginMemberId, memberId);
        return ApiResponse.success("언팔로우 성공", null);
    }

    // 팔로워 목록 조회
    @GetMapping("/{memberId}/followers")
    public ApiResponse<List<FollowMemberResponseDto>> findFollowers(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        return ApiResponse.success("팔로워 목록 조회 성공", followService.findFollowers(memberId, loginMemberId));
    }
    // 팔로잉 목록 조회
    @GetMapping("/{memberId}/followings")
    public ApiResponse<List<FollowMemberResponseDto>> findFollowings(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        return ApiResponse.success("팔로잉 목록 조회 성공", followService.findFollowings(memberId, loginMemberId));
    }
}
