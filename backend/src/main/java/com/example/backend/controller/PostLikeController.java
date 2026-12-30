package com.example.backend.controller;


import com.example.backend.model.dto.post.PostLikeResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.PostLikeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/posts/{postId}/likes")
public class PostLikeController {

    private final PostLikeService postLikeService;

    @Autowired
    public PostLikeController(PostLikeService postLikeService) {
        this.postLikeService = postLikeService;
    }

    // 좋아요 등록
    @PostMapping
    public ResponseEntity<ApiResponse<PostLikeResponseDto>> addLike(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        PostLikeResponseDto response =
                postLikeService.addLike(postId, memberId);

        return ResponseEntity.ok(
                ApiResponse.success("좋아요가 등록되었습니다.", response)
        );
    }

    // 좋아요 취소
    @DeleteMapping
    public ResponseEntity<ApiResponse<PostLikeResponseDto>> removeLike(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId) {

        PostLikeResponseDto response = postLikeService.removeLike(postId, memberId);

        return ResponseEntity.ok(
                ApiResponse.success("좋아요가 취소되었습니다.", response)
        );
    }

    // 좋아요 정보 조회
    @GetMapping
    public ResponseEntity<ApiResponse<PostLikeResponseDto>> getLikeInfo(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId){

        PostLikeResponseDto response = postLikeService.getLikeInfo(postId, memberId);

        return ResponseEntity.ok(
                ApiResponse.success("좋아요 정보를 조회했습니다.", response)
        );
    }

}
