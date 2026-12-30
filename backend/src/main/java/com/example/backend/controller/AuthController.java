package com.example.backend.controller;


import com.example.backend.model.dto.member.FindEmailRequestDto;
import com.example.backend.model.dto.member.FindEmailResponseDto;
import com.example.backend.model.dto.member.MemberLoginDto;
import com.example.backend.model.dto.member.MemberSignupDto;
import com.example.backend.model.dto.member.ResetPasswordRequestDto;
import com.example.backend.model.dto.profile.ProfileRequestDto;
import com.example.backend.security.*;
import com.example.backend.model.dto.*;
import com.example.backend.service.AccountRecoveryService;
import com.example.backend.service.AuthService;
import com.example.backend.service.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    // 가입 여부가 드러나지 않도록 일치하는 회원이 없어도 같은 문구로 응답한다
    private static final String CODE_SENT = "입력한 정보와 일치하는 회원이 있으면 인증번호를 보냈습니다.";

    private final AuthService authService;
    private final CookieManager cookieManager;
    private final AccountRecoveryService accountRecoveryService;

    @Autowired
    public AuthController(AuthService authService, CookieManager cookieManager,
                          AccountRecoveryService accountRecoveryService) {
        this.authService = authService;
        this.cookieManager = cookieManager;
        this.accountRecoveryService = accountRecoveryService;
    }

    @PostMapping(value = "/signup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Void>> signup(@RequestPart("member") MemberSignupDto dto,
                                                    @RequestParam("images") List<MultipartFile> images) {
        authService.signup(dto, images);
        return ResponseEntity.ok()
                .body(ApiResponse.success("회원가입 성공", null));
    }

    @GetMapping("/duple_email")
    public ResponseEntity<ApiResponse<Void>> dupleEmail(@RequestParam String email) {
        authService.isExistsEmail(email);
        return ResponseEntity.ok()
                .body(ApiResponse.success("사용 가능한 이메일 입니다.", null));
    }

    @GetMapping("/duple_nickname")
    public ResponseEntity<ApiResponse<Void>> dupleNickname(@RequestParam String nickname) {
        authService.isExistsNickname(nickname);
        return ResponseEntity.ok()
                .body(ApiResponse.success("사용 가능한 닉네임 입니다.", null));
    }

    @GetMapping("/duple_phone")
    public ResponseEntity<ApiResponse<Void>> duplePhone(@RequestParam String phone) {
        authService.isExistsPhone(phone);
        return ResponseEntity.ok()
                .body(ApiResponse.success("사용 가능한 전화번호 입니다.", null));
    }

    // 로그인 시 jwt 토큰을 쿠키에 저장하도록 설정한다.
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Void>> login(@RequestBody MemberLoginDto dto, HttpServletRequest request) {
        TokenResult result = authService.login(dto, request.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieManager.accessCookie(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookieManager.refreshCookie(result.refreshToken()).toString())
                .body(ApiResponse.success("로그인 성공", null));
    }

    // Access Token이 만료되어 인증을 받지 못했다면 재발급을 받기 위해서 클라이언트는 해당 요청을 호출한다.
    @PostMapping("/reissue")
    public ResponseEntity<ApiResponse<Void>> reissue(
            @CookieValue(name = CookieManager.REFRESH_COOKIE, required = false) String refreshToken) {
        TokenResult result = authService.reissue(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieManager.accessCookie(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookieManager.refreshCookie(result.refreshToken()).toString())
                .body(ApiResponse.success("토큰 재발급 성공", null));
    }

    // 로그아웃 시 브라우저에 jwt 토큰 쿠키값을 지워줘서 로그인 시 새로 인증을 받아야만 서비스를 이용할 수 있게한다.
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@CookieValue(name = CookieManager.ACCESS_COOKIE, required = false) String accessToken,
                                                    @CookieValue(name = CookieManager.REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(accessToken, refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieManager.expiredCookie(CookieManager.ACCESS_COOKIE, "/").toString())
                .header(HttpHeaders.SET_COOKIE, cookieManager.expiredCookie(CookieManager.REFRESH_COOKIE, "/api/auth").toString())
                .body(ApiResponse.success("로그아웃 성공", null));
    }

    @PostMapping("/find-email/code")
    public ResponseEntity<ApiResponse<Void>> sendFindEmailCode(@RequestBody FindEmailRequestDto dto) {
        accountRecoveryService.sendFindEmailCode(dto);
        return ResponseEntity.ok(ApiResponse.success(CODE_SENT, null));
    }

    @PostMapping("/find-email/confirm")
    public ResponseEntity<ApiResponse<FindEmailResponseDto>> findEmail(@RequestBody FindEmailRequestDto dto) {
        return ResponseEntity.ok(ApiResponse.success("이메일 찾기 성공", accountRecoveryService.findEmail(dto)));
    }

    @PostMapping("/reset-password/code")
    public ResponseEntity<ApiResponse<Void>> sendResetPasswordCode(@RequestBody ResetPasswordRequestDto dto) {
        accountRecoveryService.sendResetPasswordCode(dto);
        return ResponseEntity.ok(ApiResponse.success(CODE_SENT, null));
    }

    @PostMapping("/reset-password/confirm")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@RequestBody ResetPasswordRequestDto dto) {
        accountRecoveryService.resetPassword(dto);
        return ResponseEntity.ok(ApiResponse.success("비밀번호가 변경되었습니다.", null));
    }
}
