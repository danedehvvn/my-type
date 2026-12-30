package com.example.backend.controller;

import com.example.backend.model.dto.CommentDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.CommentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("api/posts/{postId}/comment")
public class CommentController {

    private final CommentService commentService;

    @Autowired
    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CommentDto>> create(@PathVariable("postId") Long postId,
                                                          @RequestBody CommentDto dto,
                                                          @AuthenticationPrincipal Long memberId) {
        // 대댓글은 dto에 parentId 넣어서 전달
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("댓글 작성 성공", commentService.create(postId, memberId, dto)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CommentDto>>> findAll(@PathVariable("postId") Long postId,
                                                                 @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("댓글 조회 성공", commentService.findAll(postId, memberId)));
    }

    @PutMapping("/{commentId}")
    public ResponseEntity<ApiResponse<CommentDto>> update(@PathVariable("postId") Long postId,
                                                          @PathVariable("commentId") Long commentId,
                                                          @RequestBody CommentDto dto,
                                                          @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("댓글 수정 성공", commentService.update(postId, commentId, memberId, dto)));
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("postId") Long postId,
                                                    @PathVariable("commentId") Long commentId,
                                                    @AuthenticationPrincipal Long memberId) {
        commentService.delete(postId, commentId, memberId);
        return ResponseEntity.ok(ApiResponse.success("댓글 삭제 성공", null));
    }
}
