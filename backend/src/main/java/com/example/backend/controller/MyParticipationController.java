package com.example.backend.controller;

import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.service.ParticipationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/participations")
public class MyParticipationController {

    private final ParticipationService service;

    @Autowired
    public MyParticipationController(ParticipationService service) {
        this.service = service;
    }

    // 내 신청 목록 : 내 활동 화면에서 내가 신청한 게시글들을 본다
    @GetMapping("/me")
    public ResponseEntity<List<ParticipationResponseDto>> findAllMine(@AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findAllMine(memberId));
    }
}
