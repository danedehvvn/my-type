package com.example.backend.service;

import com.example.backend.model.dto.member.AdminMemberDetailDto;
import com.example.backend.model.dto.member.AdminMemberListDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.entity.Profile;
import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.AdminMemberStatus;
import com.example.backend.model.enums.RestrictionType;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;
import com.example.backend.model.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemberService {

    private static final int MAX_PAGE_SIZE = 100;

    private final MemberRepository memberRepository;
    private final MemberRestrictionRepository memberRestrictionRepository;
    private final VerificationRepository verificationRepository;
    private final ProfileRepository profileRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final ParticipationRepository participationRepository;
    private final ReportRepository reportRepository;

    public List<AdminMemberListDto> getMembers(int pageNumber, int pageSize, String keyword) {
        if (pageNumber < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 번호는 0 이상이어야 합니다.");
        if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 크기는 1 ~ 100 사이여야 합니다.");

        PageRequest pageRequest = PageRequest.of(pageNumber, pageSize, Sort.by("name", "id"));
        String trimmed = keyword == null ? "" : keyword.trim();
        List<Member> members = (trimmed.isEmpty()
                ? memberRepository.findAllMembers(pageRequest)
                : memberRepository.findByEmailContainingOrNicknameContaining(trimmed, trimmed, pageRequest))
                .getContent();
        if (members.isEmpty()) return List.of();

        Set<Long> suspendedIds = memberRestrictionRepository.findActiveMemberIds(
                members.stream().map(Member::getId).toList(), RestrictionType.SUSPENSION, LocalDateTime.now());
        return members.stream()
                .map(member -> AdminMemberListDto.from(member, suspendedIds.contains(member.getId())))
                .toList();
    }

    public AdminMemberDetailDto getMember(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime suspendedUntil = activeUntil(memberId, RestrictionType.SUSPENSION, now);
        Map<VerifyType, Verification> verified = verificationRepository
                .findByMember_IdAndVerifyTypeInAndStatus(memberId, List.of(VerifyType.values()), VerificationStatus.VERIFIED)
                .stream().collect(Collectors.toMap(Verification::getVerifyType, Function.identity()));

        return AdminMemberDetailDto.builder()
                .id(memberId)
                .email(member.getEmail())
                .nickname(member.getNickname())
                .name(member.getName())
                .birthDate(member.getBirthDate())
                .gender(member.getGender())
                .phone(member.getPhone())
                .role(member.getRole())
                .status(AdminMemberStatus.of(member.getStatus(), suspendedUntil != null))
                .createdAt(member.getCreatedAt())
                .deletedAt(member.getDeletedAt())
                .phoneVerified(verified.containsKey(VerifyType.PHONE))
                .regionVerified(verified.containsKey(VerifyType.REGION))
                .photoVerified(isCurrentPhotoVerified(memberId, verified.get(VerifyType.PHOTO)))
                .postCount(postRepository.countByMember_IdAndDeletedAtIsNull(memberId))
                .commentCount(commentRepository.countByMember_IdAndDeletedAtIsNull(memberId))
                .meetingCount(participationRepository.countAttendedMeetings(memberId, now))
                .reportCount(reportRepository.countByReportedMember_Id(memberId))
                .warningCount(count(memberId, RestrictionType.WARNING))
                .chatRestrictionCount(count(memberId, RestrictionType.CHAT_RESTRICTION))
                .suspensionCount(count(memberId, RestrictionType.SUSPENSION))
                .suspendedUntil(suspendedUntil)
                .chatRestrictedUntil(activeUntil(memberId, RestrictionType.CHAT_RESTRICTION, now))
                .build();
    }

    private boolean isCurrentPhotoVerified(Long memberId, Verification photo) {
        if (photo == null) return false;
        return profileRepository.findByMember_Id(memberId)
                .map(Profile::getRepresentativeImageId)
                .map(imageId -> String.valueOf(imageId).equals(photo.getVerifiedValue()))
                .orElse(false);
    }

    private int count(Long memberId, RestrictionType type) {
        return memberRestrictionRepository.countRestrictionByMemberId(memberId, type);
    }

    private LocalDateTime activeUntil(Long memberId, RestrictionType type, LocalDateTime now) {
        return memberRestrictionRepository.findFinalRestriction(now, memberId, type)
                .map(MemberRestriction::getEndAt)
                .orElse(null);
    }
}
