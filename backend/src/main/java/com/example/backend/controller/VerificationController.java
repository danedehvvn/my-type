package com.example.backend.controller;

import com.example.backend.model.dto.PhoneConfirmationRequestDto;
import com.example.backend.model.dto.verification.RegionVerifyRequestDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;
import com.example.backend.service.VerificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/verifications")
public class VerificationController {

    private final VerificationService service;

    @Autowired
    public VerificationController(VerificationService service) {
        this.service = service;
    }

    // 동네 인증 : 브라우저에서 받은 위도/경도를 보낸다
    @PostMapping("/region")
    public ResponseEntity<VerificationResponseDto> verifyRegion(@AuthenticationPrincipal Long memberId,
                                                                 @RequestBody RegionVerifyRequestDto request) {
        return ResponseEntity.ok(service.verifyRegion(memberId, request));
    }

    // 내 동네 인증 정보
    @GetMapping("/region")
    public ResponseEntity<VerificationResponseDto> findRegion(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findRegion(memberId));
    }

    // 휴대폰 인증번호 받기
    @PostMapping("/phone/code")
    public ResponseEntity<Void> sendPhoneCode(@AuthenticationPrincipal Long memberId) {
        service.sendPhoneCode(memberId);
        return ResponseEntity.ok().build();
    }

    // 휴대폰 인증번호 확인
    @PostMapping("/phone/confirm")
    public ResponseEntity<VerificationResponseDto> confirmPhone(@AuthenticationPrincipal Long memberId,
                                                                @RequestBody PhoneConfirmationRequestDto request) {
        return ResponseEntity.ok(service.confirmPhone(memberId, request));
    }

    // 내 휴대폰 인증 정보
    @GetMapping("/phone")
    public ResponseEntity<VerificationResponseDto> findPhone(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findPhone(memberId));
    }
}
