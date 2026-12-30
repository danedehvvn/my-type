package com.example.backend.controller;

import com.example.backend.model.dto.participation.ParticipationRequestDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.profile.ProfileResponseDto;
import com.example.backend.model.enums.ParticipationStatus;
import com.example.backend.service.ParticipationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/posts/{postId}/participations")
public class ParticipationController {

    private final ParticipationService service;

    @Autowired
    public ParticipationController (ParticipationService service) {
        this.service = service;
    }

    // 매칭 신청 : memberId 는 로그인한 회원의 id (예호님 JWT 필터가 넣어줌)
    @PostMapping
    public ResponseEntity<ParticipationResponseDto> apply (@PathVariable Long postId,
                                                           @AuthenticationPrincipal Long memberId,
                                                           @RequestBody ParticipationRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.apply(postId, memberId, request));
    }

    // 신청자 목록 : ?status=APPLIED 처럼 붙이면 그 상태만, 안 붙이면 전체
    @GetMapping
    public ResponseEntity<List<ParticipationResponseDto>> findApplicants(@PathVariable Long postId,
                                                                         @AuthenticationPrincipal Long memberId,
                                                                         @RequestParam(required = false)
                                                                         ParticipationStatus status) {
        return ResponseEntity.ok(service.findApplicants(postId, memberId, status));
    }

    // 신청 수락
    @PutMapping("/{participationId}/accept")
    public ResponseEntity<ParticipationResponseDto> accept(@PathVariable Long postId,
                                                           @PathVariable Long participationId,
                                                           @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.accept(postId, participationId, memberId));
    }

    // 신청 거절
    @PutMapping("/{participationId}/reject")
    public ResponseEntity<ParticipationResponseDto> reject(@PathVariable Long postId,
                                                           @PathVariable Long participationId,
                                                           @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.reject(postId, participationId, memberId));
    }

    // 대기로 되돌리기
    @PutMapping("/{participationId}/reset")
    public ResponseEntity<ParticipationResponseDto> reset(@PathVariable Long postId,
                                                          @PathVariable Long participationId,
                                                          @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.reset(postId, participationId, memberId));
    }

    // 신청 취소 : 신청자 본인이 자기 신청을 취소한다
    @PutMapping("/cancel")
    public ResponseEntity<ParticipationResponseDto> cancel(@PathVariable Long postId,
                                                           @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.cancel(postId, memberId));
    }

    // 내 신청 조회 : 이 게시글에 내가 신청한 상태를 본다
    @GetMapping("/me")
    public ResponseEntity<ParticipationResponseDto> findMine(@PathVariable Long postId,
                                                             @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findMine(postId, memberId));
    }

    // 내가 차단한 회원이 참여 확정되어 있는지 확인한다 (신청 창 안내용, 누구인지는 알려 주지 않는다).
    @GetMapping("/blocked-accepted")
    public ResponseEntity<Boolean> hasBlockedAccepted(@PathVariable Long postId,
                                                      @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.hasBlockedAccepted(postId, memberId));
    }

    // 신청자 프로필 보기 : 주선자가 수락하기 전에 확인한다
    @GetMapping("/{participationId}/profile")
    public ResponseEntity<ProfileResponseDto> findApplicantProfile(@PathVariable Long postId,
                                                                   @PathVariable Long participationId,
                                                                   @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(service.findApplicantProfile(postId, participationId, memberId));
    }
}
