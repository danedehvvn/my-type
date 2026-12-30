package com.example.backend.controller;

import com.example.backend.model.dto.post.PostCreateRequestDto;
import com.example.backend.model.dto.post.PostDetailResponseDto;
import com.example.backend.model.dto.post.PostListResponseDto;
import com.example.backend.model.dto.post.PostSearchRequestDto;
import com.example.backend.model.dto.post.PostUpdateRequestDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.PostService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import org.springframework.web.multipart.MultipartFile;
import com.example.backend.model.dto.post.PostImageContentDto;
import java.util.List;
import java.net.URI;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("createdAt", "id", "meetAt", "viewCount", "fee");

    private final PostService postService;

    @Autowired
    public PostController(PostService postService) {
        this.postService = postService;
    }

    // 1. 게시글 작성
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<Long>> createPost(
            @AuthenticationPrincipal Long memberId,
            @RequestBody PostCreateRequestDto request
    ) {
        Long postId = postService.createPost(memberId, request, null);

        return ResponseEntity
                .created(URI.create("/api/posts/" + postId))
                .body(ApiResponse.success("게시글 작성 성공", postId));
    }

    // 1-1. 게시글 작성 (이미지포함)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Long>> createPostWithImage(
            @AuthenticationPrincipal Long memberId,
            @RequestPart("post") PostCreateRequestDto request,
            @RequestParam(value = "image", required = false)
            List<MultipartFile> images
    ) {
        Long postId = postService.createPost(
                memberId,
                request,
                singleImage(images)
        );

        return ResponseEntity
                .created(URI.create("/api/posts/" + postId))
                .body(ApiResponse.success("게시글 작성 성공", postId));
    }

    // 이미지 한 장 검증 메서드
    private MultipartFile singleImage(List<MultipartFile> images) {

        if (images == null || images.isEmpty()) {
            return null;
        }

        if (images.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "이미지는 최대 1장만 첨부할 수 있습니다."
            );
        }

        return images.get(0);
    }


    // 2. 게시글 목록 및 검색
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPosts(
            @ModelAttribute PostSearchRequestDto request,
            @PageableDefault(
                    size = DEFAULT_PAGE_SIZE,
                    sort = {"createdAt", "id"},
                    direction = Sort.Direction.DESC
            ) Pageable pageable,
            @AuthenticationPrincipal Long memberId
    ) {
        Page<PostListResponseDto> posts =
                postService.getPosts(request, normalizePageable(pageable), memberId);

        Map<String, Object> data = Map.of(
                "content", posts.getContent(),
                "page", posts.getNumber(),
                "size", posts.getSize(),
                "totalElements", posts.getTotalElements(),
                "totalPages", posts.getTotalPages()
        );

        return ResponseEntity.ok(ApiResponse.success("게시글 목록 조회 성공", data));
    }

    // 3. 게시글 상세 조회
    @GetMapping("/{postId}")
    public ResponseEntity<ApiResponse<PostDetailResponseDto>> getPost(
            @PathVariable("postId") Long postId,
            @RequestParam(value = "view", defaultValue = "false") boolean view,
            @AuthenticationPrincipal Long memberId
    ) {
        PostDetailResponseDto post = postService.getPost(postId, memberId, view);

        return ResponseEntity.ok(ApiResponse.success("게시글 상세 조회 성공", post));
    }

    // 4. 게시글 수정
    @PutMapping(value = "/{postId}",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<Void>> updatePost(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId,
            @RequestBody PostUpdateRequestDto request
    ) {
        postService.updatePost(postId, memberId, request, null, false);

        return ResponseEntity.ok(ApiResponse.success("게시글 수정 성공", null));
    }

    // 4-1. 이미지 포함 게시글 수정
    @PutMapping(
            value = "/{postId}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ApiResponse<Void>> updatePostWithImage(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId,
            @RequestPart("post") PostUpdateRequestDto request,
            @RequestParam(value = "image", required = false)
            List<MultipartFile> images,
            @RequestParam(
                    value = "removeImage",
                    defaultValue = "false"
            ) boolean removeImage
    ) {
        postService.updatePost(
                postId,
                memberId,
                request,
                singleImage(images),
                removeImage
        );

        return ResponseEntity.ok(
                ApiResponse.success("게시글 수정 성공", null)
        );
    }

    // 게시글 이미지 조회
    @GetMapping("/{postId}/image")
    public ResponseEntity<byte[]> getPostImage(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        PostImageContentDto image =
                postService.getPostImage(postId, memberId);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache().cachePrivate())
                .eTag("\"" + image.key() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(
                        MediaType.parseMediaType(image.contentType())
                )
                .body(image.bytes());
    }

    // 5. 게시글 모집 마감
    @PatchMapping("/{postId}/close")
    public ResponseEntity<ApiResponse<Void>> closePost(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        postService.closePost(postId, memberId);

        return ResponseEntity.ok(ApiResponse.success("모집 마감 성공", null));
    }

    // 5-2 게시글 모집 재개
    @PatchMapping("/{postId}/reopen")
    public ResponseEntity<ApiResponse<Void>> reopenPost(@PathVariable("postId") Long postId,
                                                        @AuthenticationPrincipal Long memberId){
        postService.reopenPost(postId,memberId);

        return ResponseEntity.ok(
                ApiResponse.success("모집 재개 성공",null)
        );
    }

    // 6. 게시글 모집 취소
    @PatchMapping("/{postId}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelPost(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        postService.cancelPost(postId, memberId);

        return ResponseEntity.ok(ApiResponse.success("모집 취소 성공", null));
    }

    // 7. 게시글 논리 삭제
    @DeleteMapping("/{postId}")
    public ResponseEntity<ApiResponse<Void>> deletePost(
            @PathVariable("postId") Long postId,
            @AuthenticationPrincipal Long memberId
    ) {
        postService.deletePost(postId, memberId);

        return ResponseEntity.ok(ApiResponse.success("게시글 삭제 성공", null));
    }

    // 과도한 목록 조회 및 허용하지 않은 필드로의 정렬을 제한한다.
    private Pageable normalizePageable(Pageable pageable) {
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "페이지 크기는 최대 " + MAX_PAGE_SIZE + "까지 가능합니다."
            );
        }

        Sort sort = pageable.getSort();

        for (Sort.Order order : sort) {
            if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "지원하지 않는 정렬 조건입니다."
                );
            }
        }

        // 같은 정렬 값을 가진 게시글에도 일정한 순서를 부여한다.
        if (sort.getOrderFor("id") == null) {
            sort = sort.and(Sort.by(Sort.Direction.DESC, "id"));
        }

        return PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                sort
        );
    }
}