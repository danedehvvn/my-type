package com.example.backend.service;

import com.example.backend.model.dto.FollowMemberResponseDto;
import com.example.backend.model.entity.Follow;
import com.example.backend.model.entity.Member;
import com.example.backend.model.repository.FollowRepository;
import com.example.backend.model.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FollowService {

    private final FollowRepository followRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    private final BlockService blockService;

    @Transactional
    public void follow(Long followerId, Long followingId) {
        // 1. 자기 자신 팔로우 금지
        if (followerId.equals(followingId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자기 자신은 팔로우 할 수 없음");
        }
        // 2. 상대 회원 아이디 확인
        if (!memberRepository.existsById(followingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다.");
        }
        // 어느 한쪽이라도 차단했으면 팔로우할 수 없다
        blockService.validateNotBlocked(followerId, followingId);
        // 3. 팔로우 여부 확인
        if (followRepository.existsByFollower_IdAndFollowing_Id(followerId, followingId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 팔로우한 회원입니다.");
        }
        // 4. 저장
        Member follower = memberRepository.getReferenceById(followerId);
        Member following = memberRepository.getReferenceById(followingId);
        try {                                         // 중복 클릭 검사
            followRepository.saveAndFlush(new Follow(follower, following));
        } catch (DataIntegrityViolationException e) { // 데이터 무결성 검사시 예외
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 팔로우한 회원입니다.");
        }
        notificationService.notifyFollow(following, follower);
    }
    @Transactional
    public void unfollow(Long followerId, Long followingId) {
        Follow follow = followRepository.findByFollower_IdAndFollowing_Id(followerId, followingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "팔로우하지 않은 회원입니다."));
        followRepository.delete(follow);
    }

    // 팔로워 목록을 조회한다. 보는 사람이 차단한 회원은 제외한다.
    public List<FollowMemberResponseDto> findFollowers(Long memberId, Long viewerId) {
        validateMemberExists(memberId);
        Set<Long> blockedIds = blockService.findBlockedIds(viewerId);
        return followRepository.findAllByFollowing_IdOrderByCreatedAtDesc(memberId).stream()
                .filter(follow -> !blockedIds.contains(follow.getFollower().getId()))
                .map(follow -> FollowMemberResponseDto.from(follow.getFollower()))
                .toList();
    }

    // 팔로잉 목록을 조회한다. 보는 사람이 차단한 회원은 제외한다.
    public List<FollowMemberResponseDto> findFollowings(Long memberId, Long viewerId) {
        validateMemberExists(memberId);
        Set<Long> blockedIds = blockService.findBlockedIds(viewerId);
        return followRepository.findAllByFollower_IdOrderByCreatedAtDesc(memberId).stream()
                .filter(follow -> !blockedIds.contains(follow.getFollowing().getId()))
                .map(follow -> FollowMemberResponseDto.from(follow.getFollowing()))
                .toList();
    }

    // 회원 확인
    private void validateMemberExists(Long memberId) {
        if (!memberRepository.existsById(memberId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다.");
        }
    }
}
