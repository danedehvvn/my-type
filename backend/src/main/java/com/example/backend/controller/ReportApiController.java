package com.example.backend.controller;


import com.example.backend.model.dto.ReportDto;
import com.example.backend.model.dto.ReportResponseDto;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.ReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReportApiController {

    private final ReportService reportService;

    @Autowired
    public ReportApiController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/admin/reports")
    public ResponseEntity<ApiResponse<List<ReportResponseDto>>> getReports(@RequestParam(name = "pageNumber") Integer pageNumber,
                                                                           @RequestParam(name = "pageSize") Integer pageSize,
                                                                           @RequestParam(name = "memberId", required = false) Long memberId,
                                                                           @RequestParam(name = "status", required = false) ReportStatus status) {
        List<ReportResponseDto> reports = reportService.getReports(pageNumber, pageSize, memberId, status);

        return ResponseEntity.ok()
                .body(ApiResponse.success("신고 목록을 성공적으로 가져왔습니다.", reports));
    }

    @GetMapping("/admin/reports/{id}")
    public ResponseEntity<ApiResponse<ReportResponseDto>> getReport(@PathVariable(name = "id") Long id) {
        ReportResponseDto report = reportService.findById(id);

        return ResponseEntity.ok()
                .body(ApiResponse.success("조회하신 신고의 상세정보를 성공적으로 가져왔습니다.", report));
    }

    @PatchMapping("/admin/reports/{id}")
    public ResponseEntity<ApiResponse<Void>> updateReport(@PathVariable(name = "id") Long reportId,
                                                          @RequestParam(name = "status") ReportStatus status,
                                                          @AuthenticationPrincipal Long adminId) {
        reportService.updateStatus(reportId, adminId, status);

        return ResponseEntity.ok()
                .body(ApiResponse.success("신고 상태를 변경했습니다.", null));
    }

    @PostMapping("/report")
    public ResponseEntity<ApiResponse<Void>> createReport(@RequestBody ReportDto dto,
                                                          @AuthenticationPrincipal Long userId) {
        reportService.save(dto, userId);

        return ResponseEntity.ok()
                .body(ApiResponse.success("신고 접수가 완료되었습니다.", null));
    }
}
