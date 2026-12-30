package com.example.backend.service;


import com.example.backend.model.dto.RestrictionResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.entity.Report;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.enums.RestrictionType;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.security.MemberSessionsRevoked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class AdminService {

    private static final int MAX_PAGE_SIZE = 100;

    // 누적 경고 횟수별 이용 정지 일수. 6회부터는 30일로 고정한다.
    private static final Map<Integer, Integer> SUSPENSION_DAYS_BY_WARNING_COUNT = Map.of(
            3, 3,
            4, 7,
            5, 14,
            6, 30
    );

    private final ReportService reportService;
    private final MemberRestrictionRepository memberRestrictionRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher events;

    @Autowired
    public AdminService(ReportService reportService, MemberRestrictionRepository memberRestrictionRepository,
                        MemberRepository memberRepository, NotificationService notificationService,
                        ApplicationEventPublisher events) {
        this.reportService = reportService;
        this.memberRestrictionRepository = memberRestrictionRepository;
        this.memberRepository = memberRepository;
        this.notificationService = notificationService;
        this.events = events;
    }

    public record WarningSummary(int count, Integer nextSuspensionDays) {}

    public WarningSummary getWarningSummary(Long memberId) {
        int count = memberRestrictionRepository.countRestrictionByMemberId(memberId, RestrictionType.WARNING);
        return new WarningSummary(count, suspensionDays(count + 1));
    }

    private static Integer suspensionDays(int count) {
        return SUSPENSION_DAYS_BY_WARNING_COUNT.get(Math.min(count, 6));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void warning(Long memberId, Long reportId, String reason) {
        if (reportId == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재할 신고를 선택해 주세요.");

        if (reason == null || reason.isBlank() || reason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재 사유는 1 ~ 300자여야 합니다.");

        Report report = reportService.updateStatus(reportId, memberId, ReportStatus.RESOLVED);

        Long reportedId = report.getReportedMember().getId();
        lockReportedMember(reportedId);
        MemberRestriction memberRestriction = MemberRestriction.builder()
                .member(report.getReportedMember())
                .restrictionType(RestrictionType.WARNING)
                .reason(reason)
                .report(report)
                .admin(report.getHandler())
                .build();

        memberRestrictionRepository.save(memberRestriction);

        int warningCount = memberRestrictionRepository.countRestrictionByMemberId(reportedId, RestrictionType.WARNING);
        Integer days = suspensionDays(warningCount);
        if (days == null) {
            notificationService.notifyWarning(report.getReportedMember(), warningCount);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime currentEndAt = memberRestrictionRepository
                .findFinalRestriction(now, reportedId, RestrictionType.SUSPENSION)
                .map(MemberRestriction::getEndAt)
                .orElse(now);
        LocalDateTime newEndAt = saveSuspension(report, days, reason, now).getEndAt();
        notificationService.notifyWarningToSuspension(report.getReportedMember(), warningCount,
                newEndAt.isAfter(currentEndAt) ? newEndAt : currentEndAt);
    }

    @Transactional
    public void messageBlock(Long memberId, Long reportId, Integer days, String reason) {
        if (reportId == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재할 신고를 선택해 주세요.");

        if (days == null || days < 1 || days > 30)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재 일수는 1 ~ 30일 사이여야 합니다.");

        if (reason == null || reason.isBlank() || reason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재 사유는 1 ~ 300자여야 합니다.");

        Report report = reportService.updateStatus(reportId, memberId, ReportStatus.RESOLVED);

        if (memberRestrictionRepository.findFinalRestriction(LocalDateTime.now(), report.getReportedMember().getId(), RestrictionType.CHAT_RESTRICTION).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 채팅 제재 중인 회원입니다. 신고는 '처리 완료'로 마무리해 주세요.");

        MemberRestriction memberRestriction = MemberRestriction.builder()
                .member(report.getReportedMember())
                .restrictionType(RestrictionType.CHAT_RESTRICTION)
                .report(report)
                .admin(report.getHandler())
                .reason(reason)
                .startAt(LocalDateTime.now())
                .endAt(LocalDateTime.now().plusDays(days))
                .build();

        memberRestrictionRepository.save(memberRestriction);
        notificationService.notifyChatRestricted(report.getReportedMember(), days);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void suspension(Long memberId, Long reportId, Integer days, String reason) {
        if (reportId == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재할 신고를 선택해 주세요.");

        if (days == null || days < 1 || days > 90)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이용 정지 기간은 1~90일 사이여야 합니다.");

        if (reason == null || reason.isBlank() || reason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제재 사유는 1 ~ 300자여야 합니다.");

        Report report = reportService.updateStatus(reportId, memberId, ReportStatus.RESOLVED);

        lockReportedMember(report.getReportedMember().getId());
        LocalDateTime now = LocalDateTime.now();
        if (memberRestrictionRepository.findFinalRestriction(now, report.getReportedMember().getId(), RestrictionType.SUSPENSION).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 이용 정지 중인 회원입니다. 신고는 '처리 완료'로 마무리해 주세요.");
        saveSuspension(report, days, reason, now);
        notificationService.notifySuspension(report.getReportedMember(), days);
    }

    // 같은 회원에 대한 여러 신고를 동시에 처리해도 경고 수와 정지 여부를 순서대로 확인한다.
    private void lockReportedMember(Long memberId) {
        memberRepository.findWithLockById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 회원이 존재하지 않습니다."));
    }

    private MemberRestriction saveSuspension(Report report, int days, String reason, LocalDateTime now) {
        MemberRestriction memberRestriction = MemberRestriction.builder()
                .member(report.getReportedMember())
                .restrictionType(RestrictionType.SUSPENSION)
                .report(report)
                .admin(report.getHandler())
                .reason(reason)
                .startAt(now)
                .endAt(now.plusDays(days))
                .build();

        memberRestrictionRepository.save(memberRestriction);
        events.publishEvent(new MemberSessionsRevoked(report.getReportedMember().getId()));
        return memberRestriction;
    }

    public List<RestrictionResponseDto> getRestrictions(int pageNumber, int pageSize, Long memberId) {
        if (pageNumber < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 번호는 0 이상이어야 합니다.");
        if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 크기는 1 ~ 100 사이여야 합니다.");

        LocalDateTime now = LocalDateTime.now();
        return memberRestrictionRepository.findAllWithMember(memberId, PageRequest.of(pageNumber, pageSize)).getContent().stream()
                .map(restriction -> RestrictionResponseDto.from(restriction, now))
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void liftRestriction(Long restrictionId, Long adminId, String reason) {
        validateLiftReason(reason);
        Member admin = findAdmin(adminId);
        MemberRestriction restriction = lockRestriction(restrictionId);
        LocalDateTime now = LocalDateTime.now();
        if (!restriction.isActiveAt(now))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 끝난 제재입니다.");

        LocalDateTime liftedAt = now.truncatedTo(ChronoUnit.SECONDS);
        memberRestrictionRepository.findByMember_IdAndRestrictionTypeAndEndAtAfter(
                        restriction.getMember().getId(), restriction.getRestrictionType(), now)
                .forEach(active -> active.lift(admin, reason.trim(), liftedAt));

        if (restriction.getRestrictionType() == RestrictionType.SUSPENSION) {
            notificationService.notifySuspensionLifted(restriction.getMember());
        } else {
            notificationService.notifyChatRestrictionLifted(restriction.getMember());
        }
    }

    private static void validateLiftReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "해제 사유는 1 ~ 300자여야 합니다.");
    }

    private Member findAdmin(Long adminId) {
        return memberRepository.findById(adminId)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                .filter(m -> m.getRole() == MemberRole.ADMIN)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 처리할 수 있습니다."));
    }

    private MemberRestriction lockRestriction(Long restrictionId) {
        Long memberId = memberRestrictionRepository.findMemberIdById(restrictionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 제재가 존재하지 않습니다."));
        lockReportedMember(memberId);
        return memberRestrictionRepository.findWithLockById(restrictionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 제재가 존재하지 않습니다."));
    }
}
