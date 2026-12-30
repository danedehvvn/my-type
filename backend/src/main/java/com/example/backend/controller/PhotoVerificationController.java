package com.example.backend.controller;

import com.example.backend.model.dto.verification.PhotoVerificationDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;
import com.example.backend.service.PhotoVerificationService;
import com.example.backend.service.ProfileImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PhotoVerificationController {

    private final PhotoVerificationService service;

    // 사진 인증 신청 : 셀카를 보낸다
    @PostMapping("/verifications/photo")
    public ResponseEntity<VerificationResponseDto> apply(@AuthenticationPrincipal Long memberId,
                                                         @RequestParam("selfie")MultipartFile selfie) {
        return ResponseEntity.ok(service.apply(memberId, selfie));
    }

    // 내 사진 인증 상태
    @GetMapping("/verifications/photo")
    public ResponseEntity<VerificationResponseDto> findMine(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findMine(memberId));
    }

    // 관리자 전용 (/api/admin/** 은 SecurityConfig 에서 ADMIN 만 허용)
    @GetMapping("/admin/photos")
    public ResponseEntity<List<PhotoVerificationDto>> findPending() {
        return ResponseEntity.ok(service.findPending());
    }

    @GetMapping("/admin/photos/{verificationId}/selfie")
    public ResponseEntity<byte[]> readSelfie(@PathVariable Long verificationId) {
        ProfileImageService.ImageContent image = service.readSelfie(verificationId);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(image.contentType()))
                .body(image.bytes());
    }

    @PatchMapping("/admin/photos/{verificationId}/approve")
    public ResponseEntity<Void> approve(@PathVariable Long verificationId,
                                        @RequestParam Long imageId) {
        service.approve(verificationId, imageId);
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/admin/photos/{verificationId}/reject")
    public ResponseEntity<Void> reject(@PathVariable Long verificationId) {
        service.reject(verificationId);
        return ResponseEntity.ok().build();
    }
}
