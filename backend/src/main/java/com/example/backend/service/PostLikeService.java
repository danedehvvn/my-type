package com.example.backend.service;

import com.example.backend.model.dto.post.PostLikeResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Post;
import com.example.backend.model.entity.PostLike;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.PostLikeRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.model.enums.MemberStatus;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class PostLikeService {

    private final PostLikeRepository postLikeRepository;
    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final BlockService blockService;

    @Autowired
    public PostLikeService(PostLikeRepository postLikeRepository, PostRepository postRepository,
                           MemberRepository memberRepository, BlockService blockService) {
        this.postLikeRepository = postLikeRepository;
        this.postRepository = postRepository;
        this.memberRepository = memberRepository;
        this.blockService = blockService;
    }

    //좋아요 등록
    @Transactional
    public PostLikeResponseDto addLike(Long postId, Long memberId) {

        // 로그인 여부 확인
        validateLogin(memberId);

        Member member = findMember(memberId);

        // 게시글 조회 및 잠금
        Post post = findPostForUpdate(postId);

        blockService.validateContentVisible(memberId, post.getMember().getId());

        // 중복 좋아요 확인
        boolean exists = postLikeRepository
                .existsByPost_IdAndMember_Id(postId, memberId);

        // 좋아요가 없는 경우에만 저장
        if (!exists) {
            PostLike postLike = new PostLike(post, member);
            postLikeRepository.saveAndFlush(postLike);
        }

        // 전체 좋아요 개수 조회
        long likeCount = postLikeRepository.countByPost_Id(postId);


        // 결과 반환
        return new PostLikeResponseDto(postId, likeCount, true);
    }


    //좋아요 취소
    @Transactional
    public PostLikeResponseDto removeLike(Long postId, Long memberId) {

        validateLogin(memberId);

        // 회원 조회 및 잠금
        findMember(memberId);

        // 게시글 조회 및 잠금
        Post post = findPostForUpdate(postId);

        blockService.validateContentVisible(memberId, post.getMember().getId());

        // 해당 회원의 좋아요 삭제
        postLikeRepository.deleteLike(postId, memberId);

        // 전체 좋아요 개수 조회
        long likeCount = postLikeRepository.countByPost_Id(postId);

        // 결과 반환
        return new PostLikeResponseDto(postId, likeCount, false);

    }

    public PostLikeResponseDto getLikeInfo(Long postId, Long memberId) {

        // 1. 삭제되지 않은 게시글인지 확인
        Post post = postRepository.findByIdAndDeletedAtIsNull(postId)
                .orElseThrow(PostLikeService::postNotFound);

        // 양방향 차단 여부 확인
        blockService.validateContentVisible(
                memberId,
                post.getMember().getId()
        );

        return getLikeInfoForExistingPost(post, memberId);
    }

    PostLikeResponseDto getLikeInfoForExistingPost(Post post, Long memberId){


        Long postId = post.getId();

        // 비회원은 전체 좋아요 개수만 조회
        if (memberId == null) {
            return new PostLikeResponseDto(postId, postLikeRepository.countByPost_Id(postId), false);
        }

        // 로그인 회원은 전체 좋아요 개수와 본인의 좋아요 여부 동시 조회
        PostLikeRepository.LikeSummary summary =
                postLikeRepository.summarize(postId, memberId);

        return new PostLikeResponseDto(postId, summary.getLikeCount(), summary.getMyLikeCount() > 0);
    }

    //게시글 목록의 좋아요 정보 일괄 조회
    public Map<Long, PostLikeResponseDto> getLikeInfoForPosts(Collection<Long> postIds, Long memberId) {

        if (postIds.isEmpty()) {
            return Map.of();
        }

        // 게시글별 좋아요 개수 저장
        Map<Long, Long> counts = new HashMap<>();

        for (PostLikeRepository.LikeCount row : postLikeRepository.countByPostIds(postIds)) {
            counts.put(row.getPostId(), row.getLikeCount());
        }

        // 현재 회원이 좋아요를 등록한 게시글 ID
        Set<Long> likePostIds = memberId == null ? Set.of() : new HashSet<>(
                postLikeRepository.findLikedPostIds(postIds, memberId)
        );

        // 게시글 ID를 기준으로 좋아요 정보 구성
        Map<Long, PostLikeResponseDto> result = new HashMap<>();

        for (Long postId : postIds) {
            result.put(postId,
                    new PostLikeResponseDto(postId, counts.getOrDefault(postId, 0L), likePostIds.contains(postId))
            );
        }

        return result;

    }

    // 게시글 조회 및 잠금
    private Post findPostForUpdate(Long postId) {
        return postRepository.findByIdForUpdate(postId)
                .orElseThrow(PostLikeService::postNotFound);
    }

    // 회원 조회
    private Member findMember(Long memberId){
        Member member = memberRepository.findByIdForShare(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."
                ));

        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "활성 회원만 좋아요 기능을 이용할 수 있습니다."
            );
        }

        return member;
    }

    // 로그인 여부 확인
    private void validateLogin(Long memberId) {
        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }
    }

    // 게시글 조회 실패
    private static ResponseStatusException postNotFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "게시글이 존재하지 않습니다."
        );
    }

    // 회원 탈퇴 시 등록한 좋아요 전체 삭제
    @Transactional
    public void deleteAllByMember(Long memberId) {
        postLikeRepository.deleteAllByMemberId(memberId);
    }

}
