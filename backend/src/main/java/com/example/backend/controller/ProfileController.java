package com.example.backend.controller;

import com.example.backend.security.ApiResponse;
import com.example.backend.model.dto.profile.ProfileRequestDto;
import com.example.backend.service.ProfileAccessService;
import com.example.backend.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.example.backend.model.dto.profile.ProfileResponseDto;

@RestController
@RequestMapping("/api/profiles")
@RequiredArgsConstructor

public class ProfileController {

    private final ProfileService profileService;
    private final ProfileAccessService profileAccessService;

    // POST -> 프로필 등록
    @PostMapping
    public ResponseEntity<ApiResponse<Long>> create(
            @AuthenticationPrincipal Long memberId,
            @RequestBody ProfileRequestDto request
    ) {
        Long profileId = profileService.create(memberId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("프로필 등록 성공", profileId));
    }

    @GetMapping("/me")
    public ApiResponse<ProfileResponseDto> findMine(
            @AuthenticationPrincipal Long memberId
    ) {
        return ApiResponse.success("내 프로필 조회 성공", profileService.findByMemberId(memberId, memberId));
    }
    
    @PutMapping("/me")
    public ApiResponse<ProfileResponseDto> updateMine(
            @AuthenticationPrincipal Long memberId,
            @RequestBody ProfileRequestDto request
    ) {
        profileService.update(memberId, request);
        ProfileResponseDto updated = profileService.findByMemberId(memberId, memberId);
        return ApiResponse.success("프로필 수정 완료", updated);
    }

    @GetMapping("/{memberId}")
    public ApiResponse<ProfileResponseDto> findByMemberId(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        // 주선자의 신청자 프로필 확인은 막지 않도록 서비스가 아닌 여기서 검사한다.
        profileAccessService.validateCanView(loginMemberId, memberId);
        return ApiResponse.success("프로필 조회 성공", profileService.findByMemberId(memberId, loginMemberId));
    }
}
