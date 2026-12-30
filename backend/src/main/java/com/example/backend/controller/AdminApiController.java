package com.example.backend.controller;

import com.example.backend.model.dto.MemberRestrictionDto;
import com.example.backend.model.dto.RestrictionLiftDto;
import com.example.backend.model.dto.RestrictionResponseDto;
import com.example.backend.model.dto.member.AdminMemberDetailDto;
import com.example.backend.model.dto.member.AdminMemberListDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.AdminMemberService;
import com.example.backend.service.AdminService;
import com.example.backend.service.VerificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminApiController {

    private final AdminMemberService adminMemberService;
    private final AdminService adminService;
    private final VerificationService verificationService;

    @Autowired
    public AdminApiController(AdminMemberService adminMemberService,
                              AdminService adminService,
                              VerificationService verificationService) {
        this.adminMemberService = adminMemberService;
        this.adminService = adminService;
        this.verificationService = verificationService;
    }

    @GetMapping("/members")
    public ResponseEntity<ApiResponse<List<AdminMemberListDto>>> getMembers(@RequestParam(name = "pageNumber") Integer pageNumber,
                                                                           @RequestParam(name = "pageSize") Integer pageSize,
                                                                           @RequestParam(name = "keyword", required = false) String keyword) {
        List<AdminMemberListDto> members = adminMemberService.getMembers(pageNumber, pageSize, keyword);
        return ResponseEntity.ok()
                .body(ApiResponse.success("회원 정보를 가져오는데 성공하였습니다.", members));
    }

    @GetMapping("/members/{memberId}")
    public ResponseEntity<ApiResponse<AdminMemberDetailDto>> getMember(@PathVariable Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("회원 상세 정보를 조회했습니다.", adminMemberService.getMember(memberId)));
    }

    // 주선자 검증 화면 : 신청한 회원의 휴대폰/동네 인증 결과
    @GetMapping("/members/{memberId}/verifications")
    public ResponseEntity<ApiResponse<List<VerificationResponseDto>>> getVerifications(@PathVariable Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("인증 결과를 가져오는데 성공하였습니다.",
                verificationService.findHostVerifications(memberId)));
    }

    @GetMapping("/members/{memberId}/warnings")
    public ResponseEntity<ApiResponse<AdminService.WarningSummary>> getWarningSummary(@PathVariable Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("누적 경고를 조회했습니다.", adminService.getWarningSummary(memberId)));
    }

    @PostMapping("/reports/warning")
    public ResponseEntity<ApiResponse<Void>> warning(@RequestBody MemberRestrictionDto dto,
                                                          @AuthenticationPrincipal Long memberId) {
        adminService.warning(memberId, dto.reportId(), dto.reason());
        return ResponseEntity.ok()
                .body(ApiResponse.success("제재가 성공적으로 처리되었습니다.", null));
    }

    @PostMapping({"/reports", "/reports/message"})
    public ResponseEntity<ApiResponse<Void>> messageBlock(@RequestBody MemberRestrictionDto dto,
                                                          @AuthenticationPrincipal Long memberId) {
        adminService.messageBlock(memberId, dto.reportId(), dto.days(), dto.reason());
        return ResponseEntity.ok()
                .body(ApiResponse.success("제재가 성공적으로 처리되었습니다.", null));
    }

    @PostMapping("/reports/suspension")
    public ResponseEntity<ApiResponse<Void>> suspension(@RequestBody MemberRestrictionDto dto,
                                                        @AuthenticationPrincipal Long memberId) {
        adminService.suspension(memberId, dto.reportId(), dto.days(), dto.reason());
        return ResponseEntity.ok()
                .body(ApiResponse.success("제재가 성공적으로 처리되었습니다.", null));
    }

    @GetMapping("/restrictions")
    public ResponseEntity<ApiResponse<List<RestrictionResponseDto>>> getRestrictions(@RequestParam(name = "pageNumber") Integer pageNumber,
                                                                                     @RequestParam(name = "pageSize") Integer pageSize,
                                                                                     @RequestParam(name = "memberId", required = false) Long memberId) {
        return ResponseEntity.ok()
                .body(ApiResponse.success("제재 내역을 성공적으로 불러왔습니다.", adminService.getRestrictions(pageNumber, pageSize, memberId)));
    }

    @PatchMapping("/restrictions/{id}/lift")
    public ResponseEntity<ApiResponse<Void>> liftRestriction(@PathVariable(name = "id") Long restrictionId,
                                                             @RequestBody RestrictionLiftDto dto,
                                                             @AuthenticationPrincipal Long adminId) {
        adminService.liftRestriction(restrictionId, adminId, dto.reason());
        return ResponseEntity.ok()
                .body(ApiResponse.success("제재를 해제했습니다.", null));
    }

}
