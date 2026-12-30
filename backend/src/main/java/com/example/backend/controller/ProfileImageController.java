package com.example.backend.controller;

import com.example.backend.model.dto.profile.ProfileImageResponseDto;
import com.example.backend.model.dto.profile.ProfileImagesResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.ProfileImageService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profiles")
@RequiredArgsConstructor
public class ProfileImageController {

    private final ProfileImageService imageService;

    // 프로필 사진 등록
    @PostMapping(
            value = "/me/images",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ApiResponse<ProfileImageResponseDto>> upload(
            @AuthenticationPrincipal Long memberId,
            @RequestParam("image") MultipartFile image,
            @RequestParam(
                    name = "representative",
                    defaultValue = "false"
            ) boolean representative
    ) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "사진 등록 성공",
                        imageService.upload(
                                memberId, image, representative
                        )
                ));
    }

    // 대표 사진 변경
    @PatchMapping("/me/images/{imageId}/representative")
    public ApiResponse<ProfileImageResponseDto> setRepresentative(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long imageId
    ) {

        return ApiResponse.success(
                "대표 사진 변경 성공",
                imageService.setRepresentative(memberId, imageId)
        );
    }

    // 사진 삭제
    @DeleteMapping("/me/images/{imageId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long imageId
    ) {

        imageService.delete(memberId, imageId);

        return ApiResponse.success(
                "사진 삭제 성공",
                null
        );
    }

    // 내 사진 목록 조회
    @GetMapping("/me/images")
    public ApiResponse<ProfileImagesResponseDto> findMine(
            @AuthenticationPrincipal Long memberId
    ) {

        return ApiResponse.success(
                "사진 조회 성공",
                imageService.findVisible(memberId, memberId)
        );
    }

    // 다른 회원의 공개 사진 목록 조회
    @GetMapping("/{memberId}/images")
    public ApiResponse<ProfileImagesResponseDto> findVisible(
            @AuthenticationPrincipal Long viewerId,
            @PathVariable Long memberId
    ) {

        return ApiResponse.success(
                "사진 조회 성공",
                imageService.findVisible(viewerId, memberId)
        );
    }

    // 실제 이미지 파일 조회
    @GetMapping("/{memberId}/images/{imageId}/content")
    public ResponseEntity<byte[]> readVisible(
            @AuthenticationPrincipal Long viewerId,
            @PathVariable Long memberId,
            @PathVariable Long imageId
    ) {

        ProfileImageService.ImageContent image =
                imageService.readVisible(
                        viewerId,
                        memberId,
                        imageId
                );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache().cachePrivate())
                .eTag("\"" + imageId + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(
                        MediaType.parseMediaType(image.contentType())
                )
                .body(image.bytes());
    }
}