package com.example.backend.controller;

import com.example.backend.model.enums.TermsType;
import com.example.backend.service.AgreementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/agreements")
@RequiredArgsConstructor
public class AgreementController {

    private final AgreementService service;

    // 내가 동의했는지 : true / false
    @GetMapping("/{termsType}")
    public ResponseEntity<Boolean> isAgreed(@AuthenticationPrincipal Long memberId,
                                            @PathVariable TermsType termsType) {
        return ResponseEntity.ok(service.isAgreed(memberId, termsType));
    }

    // 동의하기
    @PostMapping("/{termsType}")
    public ResponseEntity<Void> agree(@AuthenticationPrincipal Long memberId,
                                      @PathVariable TermsType termsType) {
        service.agree(memberId, termsType);
        return ResponseEntity.ok().build();
    }
}
