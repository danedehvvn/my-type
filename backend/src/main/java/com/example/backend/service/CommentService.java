package com.example.backend.service;

import com.example.backend.model.dto.CommentDto;
import com.example.backend.model.entity.Comment;
import com.example.backend.model.entity.Post;
import com.example.backend.model.repository.CommentRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.PostRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentService {

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    private final BlockService blockService;

    @Transactional
    public CommentDto create(Long postId, Long memberId, CommentDto dto) {
        validateContent(dto.content());
        Post post = postRepository.findById(postId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글 없음"));

        blockService.validateContentVisible(
                memberId,
                post.getMember().getId()
        );

        Comment parent = null;
        if (dto.parentId() != null) {
            parent = new Filter(dto.parentId()).isActive().get();
            if (!parent.getPost().getId().equals(postId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "다른 게시글의 댓글에는 답글을 달 수 없음");
            }
            if (parent.getParent() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "대댓글에는 답글을 달 수 없음");
            }
            // 부모 댓글 작성자와의 차단 여부 확인
            blockService.validateContentVisible(
                    memberId,
                    parent.getMember().getId()
            );
        }

        Comment comment = Comment.builder()
                .post(post)
                .member(memberRepository.getReferenceById(memberId))
                .parent(parent)
                .content(dto.content())
                .build();
        CommentDto saved = CommentDto.from(commentRepository.saveAndFlush(comment));

        // 답글은 부모 댓글 작성자에게, 댓글은 게시글 작성자에게 알림
        notificationService.notifyComment(parent != null ? parent.getMember() : post.getMember(),
                memberRepository.getReferenceById(memberId), post);
        return saved;
    }

    // 댓글 목록을 조회한다. 보는 사람이 차단한 회원의 댓글과 그 아래 답글은 제외한다.
    public List<CommentDto> findAll(Long postId, Long viewerId) {
        Post post = postRepository.findById(postId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글 없음"));

        Set<Long> blockedIds = blockService.findBlockedIds(viewerId);
        // 게시글 작성자와 차단 관계라면 댓글 조회도 불가
        if (blockedIds.contains(post.getMember().getId())) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "게시글 없음"
            );
        }

        List<Comment> all = commentRepository.findByPostIdOrderByCreatedAtDescIdDesc(postId);
        Map<Long, List<CommentDto>> childMap = new HashMap<>();
        List<CommentDto> result = new ArrayList<>();

        for (Comment entity : all) {
            if (blockedIds.contains(entity.getMember().getId())) continue; // 차단한 회원의 댓글 제외
            // 해당 entity에 부모가 존재하는 경우 childMap에 추가
            if (entity.getParent() != null) {
                if(entity.getDeletedAt() != null) continue; // 삭제된 대댓글 제외
                childMap.computeIfAbsent(entity.getParent().getId(), _ -> new ArrayList<>())
                        .add(CommentDto.from(entity));
            }
            // 부모가 없는 경우 결과에 추가
            else {
                result.add(CommentDto.from(entity,
                        childMap.computeIfAbsent(entity.getId(), _ -> new ArrayList<>())));
            }
        }
        // 대댓글 없는 댓글이 삭제된 경우 제거
        result.removeIf(c -> c.deleted() && c.children().isEmpty());
        return result;
    }

    @Transactional
    public CommentDto update(Long postId, Long commentId, Long memberId, CommentDto dto) {
        Post post = postRepository.findById(postId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글 없음"));

        blockService.validateContentVisible(
                memberId,
                post.getMember().getId()
        );

        validateContent(dto.content());
        Comment comment = new Filter(commentId).isActive().isOwner(memberId).isPost(postId).get();
        // 답글을 수정할 때 부모 댓글 작성자와의 차단 관계 확인
        if (comment.getParent() != null) {

            blockService.validateContentVisible(
                    memberId,
                    comment.getParent().getMember().getId()
            );
        }
        comment.setContent(dto.content());
        // updatedAt 반영
        commentRepository.flush();
        return CommentDto.from(comment);
    }

    @Transactional
    public void delete(Long postId, Long commentId, Long memberId) {
        postRepository.findById(postId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글 없음"));
        Comment comment = new Filter(commentId).isActive().isOwner(memberId).isPost(postId).get();
        comment.setDeletedAt(LocalDateTime.now());
    }

    private static void validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "빈 댓글은 작성할 수 없습니다.");
        }
        if (content.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "500자를 초과하여 작성할 수 없습니다.");
        }
    }

    private class Filter {
        private final Comment entity;

        public Filter(Long commentId) {
            this.entity = commentRepository.findById(commentId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "댓글이 없습니다."));
        }

        public Filter isActive() {
            if (entity.getDeletedAt() != null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "삭제된 상태입니다.");
            }
            return this;
        }

        public Filter isOwner(Long memberId) {
            if (!entity.getMember().getId().equals(memberId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "작성자만 가능합니다.");
            }
            return this;
        }

        public Filter isPost(Long postId) {
            if(!entity.getPost().getId().equals(postId)){
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 게시물의 댓글이 아닙니다.");
            }
            return this;
        }

        public Comment get() {
            return entity;
        }
    }
}
