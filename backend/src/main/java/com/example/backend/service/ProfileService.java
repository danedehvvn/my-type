package com.example.backend.service;

import com.example.backend.model.dto.host.HostRatingSummaryDto;
import com.example.backend.model.entity.MemberTag;
import com.example.backend.model.entity.Profile;
import com.example.backend.model.dto.profile.ProfileRequestDto;
import com.example.backend.model.entity.Tag;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.TagType;
import com.example.backend.model.repository.*;
import com.example.backend.model.dto.profile.ProfileResponseDto;
import com.example.backend.model.dto.TagResponseDto;
import com.example.backend.model.entity.Member;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)

public class ProfileService {

    private static final int MAX_INTEREST_COUNT = 5;
    private static final int MAX_CHARM_COUNT = 3;
    private static final int MAX_INTRODUCTION_LENGTH = 1000;

    private final ProfileRepository profileRepository;
    private final MemberTagRepository memberTagRepository;
    private final TagRepository tagRepository;
    private final MemberRepository memberRepository;
    private final EntityManager entityManager;
    private final FollowRepository followRepository;
    private final HostRatingRepository hostRatingRepository;

    @Transactional
    public Long create(Long memberId, ProfileRequestDto request) {
        // 1. 회원 존재 확인
        if (!memberRepository.existsById(memberId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다.");
        }

        // 2. 회원 프로필 1:1 (DB 오류 방지)
        if (profileRepository.findByMember_Id(memberId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 프로필이 등록된 회원입니다.");
        }

        // 3. 검증
        validateIntroduction(request.introduction());
        List<Tag> tags = findRequestTags(request);

        // 4. 회원 참조만 가져오기
        Member memberRef = entityManager.getReference(Member.class, memberId);

        Profile profile = Profile.builder()
                .member(memberRef)
                .introduction(request.introduction().strip())
                .build();
        profileRepository.save(profile);

        // 5. 태그 선택시 태그 추가
        List<MemberTag> memberTags = tags.stream()
                .map(tag -> MemberTag.builder()
                        .member(memberRef)
                        .tag(tag)
                        .build())
                .toList();
        memberTagRepository.saveAll(memberTags);

        return profile.getId();
    }

    // 보는 사람 정보 없이 프로필만 필요한 곳용 (예: 주선자의 신청자 프로필 확인)
    // 다른 팀원 코드가 이미 인자 1개로 호출하고 있어서, 기존 호출이 깨지지 않게 남겨둠
    public ProfileResponseDto findByMemberId(Long memberId) {
        return findByMemberId(memberId, null);   // 보는 사람 없음 → 아래 메서드에서 followedByMe = false
    }                                            // ← 내 메서드를 닫는 괄호 (새로 추가)

    // 회원 가입용 프로필 생성 함수 (develop에서 온 코드, 그대로 유지)
    @Transactional
    public Long createForSignup(Member member, ProfileRequestDto request) {
        validateIntroduction(request.introduction());
        List<Tag> tags = findRequestTags(request);
        Profile profile = Profile.builder()
                .member(member)
                .introduction(request.introduction().strip())
                .build();
        profileRepository.save(profile);
        List<MemberTag> memberTags = tags.stream()
                .map(tag -> MemberTag.builder()
                        .member(member)
                        .tag(tag)
                        .build())
                .toList();
        memberTagRepository.saveAll(memberTags);
        return profile.getId();
    }

    // 회원 번호로 프로필 조회 (내 프로필, 다른 회원 프로필 조회)
    public ProfileResponseDto findByMemberId(Long memberId, Long viewerId) {
        // 1. 회원 조회
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다."));

        // 2. 프로필 조회
        Profile profile = profileRepository.findByMember_Id(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "프로필이 등록되지 않은 회원입니다."));

        // 3. 태그(id) 분류 조회
        List<Long> tagIds = memberTagRepository.findByMember_Id(memberId).stream()
                .map(memberTag -> memberTag.getTag().getId())
                .toList();

        // 4. 태그를 DTO로 변환 (N+1) 방지)
        List<TagResponseDto> tags = tagRepository.findAllById(tagIds).stream()
                .map(TagResponseDto::from)
                .toList();

        // 5. 종류별로 나누기
        List<TagResponseDto> interests = tags.stream()
                .filter(tag -> tag.tagType() == TagType.INTEREST)
                .toList();
        List<TagResponseDto> charms = tags.stream()
                .filter(tag -> tag.tagType() == TagType.CHARM)
                .toList();

        // 6. 팔로우 정보
        long followerCount = followRepository.countByFollowing_Id(memberId);
        long followingCount = followRepository.countByFollower_Id(memberId);
        boolean followedByMe = viewerId != null
                && !memberId.equals(viewerId)
                && followRepository.existsByFollower_IdAndFollowing_Id(viewerId, memberId);

        // 7. 주선자 정보
        HostRatingSummaryDto ratingSummary = null;
        if(member.getRole() != MemberRole.USER) {
            ratingSummary = hostRatingRepository.findSummaryByRateeId(memberId);
        }

        return new ProfileResponseDto(
                member.getId(),
                member.getNickname(),
                profile.getIntroduction(),
                interests,
                charms,
                followerCount,
                followingCount,
                followedByMe,
                member.getRole(),
                ratingSummary == null ? 0 : ratingSummary.avgScore(),
                ratingSummary == null ? 0 : ratingSummary.ratingCount()
        );
    }

    @Transactional
    public void update(Long memberId, ProfileRequestDto request) {
        // 1. 프로필 조회 (영속성 컨텍스트)
        Profile profile = profileRepository.findByMember_Id(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "프로필이 등록되지 않은 회원입니다."));

        // 2. 검증
        validateIntroduction(request.introduction());
        List<Tag> tags = findRequestTags(request);

        // 3. 자기소개 수정
        profile.setIntroduction(request.introduction().strip());

        // 4. 기존 태그 삭제 -> 추가 저장
        List<MemberTag> oldTags = memberTagRepository.findByMember_Id(memberId);
        memberTagRepository.deleteAllInBatch(oldTags);

        Member memberRef = memberRepository.getReferenceById(memberId);
        List<MemberTag> newTags = tags.stream()
                .map(tag -> MemberTag.builder()
                        .member(memberRef)
                        .tag(tag)
                        .build())
                .toList();
        memberTagRepository.saveAll(newTags);
    }

    // 자기소개
    private void validateIntroduction(String introduction) {
        if (introduction == null || introduction.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자기소개를 입력해주세요.");
        }
        if (introduction.strip().length() > MAX_INTRODUCTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자기소개는 1000자까지만 가능합니다.");
        }
    }

    // 관심사, 매력 태그 검증 및 목록 합침
    private List<Tag> findRequestTags(ProfileRequestDto request) {
        List<Tag> tags = new ArrayList<>();
        tags.addAll(findTags(request.interestTagIds(), TagType.INTEREST, MAX_INTEREST_COUNT));
        tags.addAll(findTags(request.charmTagIds(), TagType.CHARM, MAX_CHARM_COUNT));
        return tags;
    }

    // 태그 ID 목록 검증 후 실제 태그 엔티티로 변경해 반환
    private List<Tag> findTags(List<Long> tagIds, TagType expectedType, int maxCount) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        if (tagIds.size() > maxCount) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, expectedType + "태그는 최대" + maxCount + "개까지 선택할 수 있습니다.");
        }
        if (new HashSet<>(tagIds).size() != tagIds.size()) { // 태그 중복 방지
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "같은 태그를 중복 선택할 수 없습니다.");
        }
        List<Tag> tags = tagRepository.findAllById(tagIds);
        if (tags.size() != tagIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "존재하지 않는 태그가 포함되어 있습니다.");
        }
        for (Tag tag : tags) {
            if (tag.getTagType() != expectedType) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "관심사 혹은 태그가 올바르지 않습니다." + tag.getName());
            }
        }
        return tags;
    }
}
