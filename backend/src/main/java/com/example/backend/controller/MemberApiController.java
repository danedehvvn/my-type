package com.example.backend.controller;


import com.example.backend.model.dto.member.MemberDeleteDto;
import com.example.backend.model.dto.member.MemberEditDto;
import com.example.backend.model.dto.member.MemberResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.security.CookieManager;
import com.example.backend.security.TokenResult;
import com.example.backend.service.MemberService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class MemberApiController {

    private final MemberService memberService;
    private final CookieManager cookieManager;

    @Autowired
    public MemberApiController(MemberService memberService, CookieManager cookieManager) {
        this.memberService = memberService;
        this.cookieManager = cookieManager;
    }

    @GetMapping("/members/me")
    public ResponseEntity<ApiResponse<MemberResponseDto>> getMe(@AuthenticationPrincipal Long memberId) {
        MemberResponseDto member = memberService.getMemberById(memberId);
        return ResponseEntity.ok()
                .body(ApiResponse.success("내 정보를 성공적으로 가져왔습니다.", member));
    }

    @PatchMapping("/members/me")
    public ResponseEntity<ApiResponse<Void>> editMember(@RequestBody MemberEditDto dto, @AuthenticationPrincipal Long memberId) {
        TokenResult result = memberService.update(dto, memberId);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieManager.accessCookie(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookieManager.refreshCookie(result.refreshToken()).toString())
                .body(ApiResponse.success("회원정보가 정상적으로 수정되었습니다.", null));
    }

    @DeleteMapping("/members/me")
    public ResponseEntity<ApiResponse<Void>> deleteMe(@RequestBody MemberDeleteDto dto, @AuthenticationPrincipal Long memberId,
                                                      @CookieValue(name = CookieManager.ACCESS_COOKIE) String accessToken) {
        memberService.delete(dto.password(), memberId, accessToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieManager.expiredCookie(CookieManager.ACCESS_COOKIE, "/").toString())
                .header(HttpHeaders.SET_COOKIE, cookieManager.expiredCookie(CookieManager.REFRESH_COOKIE, "/api/auth").toString())
                .body(ApiResponse.success("회원 탈퇴가 정상적으로 처리되었습니다.", null));
    }
}
