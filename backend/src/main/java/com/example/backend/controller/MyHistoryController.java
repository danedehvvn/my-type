package com.example.backend.controller;

import com.example.backend.model.dto.MyReportDto;
import com.example.backend.model.dto.MyRestrictionDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.MyHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me")
public class MyHistoryController {

    private final MyHistoryService myHistoryService;

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<List<MyReportDto>>> getReports(@AuthenticationPrincipal Long memberId,
                                                                     @RequestParam(defaultValue = "0") int pageNumber,
                                                                     @RequestParam(defaultValue = "20") int pageSize) {
        return ResponseEntity.ok(ApiResponse.success("내 신고 내역을 조회했습니다.",
                myHistoryService.getReports(memberId, pageNumber, pageSize)));
    }

    @GetMapping("/restrictions")
    public ResponseEntity<ApiResponse<List<MyRestrictionDto>>> getRestrictions(@AuthenticationPrincipal Long memberId,
                                                                               @RequestParam(defaultValue = "0") int pageNumber,
                                                                               @RequestParam(defaultValue = "20") int pageSize) {
        return ResponseEntity.ok(ApiResponse.success("내 제재 내역을 조회했습니다.",
                myHistoryService.getRestrictions(memberId, pageNumber, pageSize)));
    }
}
