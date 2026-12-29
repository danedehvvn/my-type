package com.example.backend.service;

import com.example.backend.model.dto.participation.ApplicantProfileDto;
import com.example.backend.model.dto.participation.ParticipationRequestDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.profile.ProfileResponseDto;
import com.example.backend.model.entity.Participation;
import com.example.backend.model.enums.ParticipationStatus;

import java.util.List;

public interface ParticipationService {
    // 매칭 신청 (REQ-PST-007)
    ParticipationResponseDto apply(Long postId, Long memberId, ParticipationRequestDto request);

    // 신청자 목록 (REQ-PST-011) : status 가 null 이면 전체
    List<ParticipationResponseDto> findApplicants(Long postId, Long memberId, ParticipationStatus  status);

    // 수락 / 거절 (REQ-PST-008)
    ParticipationResponseDto accept(Long postId, Long participationId, Long memberId);

    ParticipationResponseDto reject(Long postId, Long participationId, Long memberId);

    // 수락 / 거절한 신청을 대기로 되돌리기 (REQ-PST-011)
    ParticipationResponseDto reset(Long postId, Long participationId, Long memberId);

    // 신청 취소 (REQ-PST-009)
    ParticipationResponseDto cancel(Long postId, Long memberId);

    // 내 신청 조회 : 이 게시글에 내가 신청한 내역
    ParticipationResponseDto findMine(Long postId, Long memberId);

    // 내가 차단한 회원이 이 게시글에 참여 확정되어 있는지 확인한다.
    boolean hasBlockedAccepted(Long postId, Long memberId);

    // 내 신청 목록 : 내가 신청한 모든 게시글 (내 활동 화면)
    List<ParticipationResponseDto> findAllMine(Long memberId);

    // 신청자 프로필 : 성별, 나이, 관심사 (신청자 목록 화면)
    List<ApplicantProfileDto> findApplicantProfiles(Long postId, Long memberId);

    // 마감 후 1시간이 지나도 대기 중인 신청을 자동으로 거절
    List<Long> findExpiredPostIds();
    void rejectExpired(Long postId);

    // 수락 결과가 확정돼서 채팅방을 만들어야 하는 게시글 번호 목록
    List<Long> findPostIdsForChatRoom();

    // 회원 탈퇴 시 대기 / 수락 중인 신청을 모두 취소한다
    void cancelAllByMember(Long memberId);

    // 게시글 모집 취소 시 대기 / 수락 참여자를 전부 거절로 바꾼다
    void rejectAllByPost(Long postId);

    // 신청자 프로필 보기 (REQ-PST-010)
    ProfileResponseDto findApplicantProfile(Long postId, Long participationId, Long memberId);

    // 참가비가 있는 미팅 : 신청을 결제 대기 상태로 준비
    Participation preparePaid(Long postId, Long memberId, String message);

    // 참가비 결제 전 확인
    void validatePayable(Long participationId, Long memberId);

    // 참가비 결제 완료
    ParticipationResponseDto completePaid(Long participationId, Long memberId);
}
