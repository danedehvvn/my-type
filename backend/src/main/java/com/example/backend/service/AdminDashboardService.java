package com.example.backend.service;

import com.example.backend.model.dto.AdminDashboardDto;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {

    private final MemberRepository memberRepository;
    private final ReportRepository reportRepository;
    private final MemberRestrictionRepository memberRestrictionRepository;
    private final HostRepository hostRepository;
    private final VerificationRepository verificationRepository;
    private final PostCancellationRequestRepository postCancellationRequestRepository;
    private final PostRepository postRepository;

    public AdminDashboardDto getDashboard() {
        return new AdminDashboardDto(
                memberRepository.countByStatus(MemberStatus.ACTIVE),
                memberRepository.countByCreatedAtGreaterThanEqual(LocalDate.now().atStartOfDay()),
                reportRepository.countByStatus(ReportStatus.RECEIVED),
                memberRestrictionRepository.countActiveMembers(RestrictionType.SUSPENSION, LocalDateTime.now()),
                hostRepository.countByStatus(HostApplicationStatus.PENDING),
                verificationRepository.countByVerifyTypeAndStatus(VerifyType.PHOTO, VerificationStatus.PENDING),
                postCancellationRequestRepository.countByStatus(PostCancellationStatus.PENDING),
                postRepository.countByDeletedAtIsNull());
    }
}
