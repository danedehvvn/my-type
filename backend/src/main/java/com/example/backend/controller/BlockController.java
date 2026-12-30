package com.example.backend.controller;

import com.example.backend.model.dto.BlockMemberResponseDto;
import com.example.backend.model.dto.ContactBlockRequestDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.BlockService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/blocks")
@RequiredArgsConstructor
public class BlockController {

    private final BlockService blockService;

    /** 회원을 차단한다. */
    @PostMapping("/{memberId}")
    public ResponseEntity<ApiResponse<Void>> block(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        blockService.block(loginMemberId, memberId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("차단 성공", null));
    }

    /** 차단을 해제한다. */
    @DeleteMapping("/{memberId}")
    public ApiResponse<Void> unblock(
            @AuthenticationPrincipal Long loginMemberId,
            @PathVariable Long memberId
    ) {
        blockService.unblock(loginMemberId, memberId);
        return ApiResponse.success("차단 해제 성공", null);
    }

    /** 내 차단 목록을 조회한다. */
    @GetMapping
    public ApiResponse<List<BlockMemberResponseDto>> findBlocks(@AuthenticationPrincipal Long loginMemberId) {
        return ApiResponse.success("차단 목록 조회 성공", blockService.findBlocks(loginMemberId));
    }

    /** 연락처에 있는 회원을 모두 차단하고, 새로 차단한 인원을 돌려준다. */
    @PostMapping("/contacts")
    public ApiResponse<Integer> blockContacts(
            @AuthenticationPrincipal Long loginMemberId,
            @RequestBody ContactBlockRequestDto request) {
        return ApiResponse.success("지인 차단 성공", blockService.blockContacts(loginMemberId, request.phones()));
    }

    /** 지인 차단 인원을 조회한다. */
    @GetMapping("/contacts")
    public ApiResponse<Integer> countContacts(@AuthenticationPrincipal Long loginMemberId) {
        return ApiResponse.success("지인 차단 인원 조회 성공", blockService.countContacts(loginMemberId));
    }

    /** 지인 차단을 모두 해제한다 */
    @DeleteMapping("/contacts")
    public ApiResponse<Void> unblockContacts(@AuthenticationPrincipal Long loginMemberId) {
        blockService.unblockContacts(loginMemberId);
        return ApiResponse.success("지인 차단 해제 성공", null);
    }

}
