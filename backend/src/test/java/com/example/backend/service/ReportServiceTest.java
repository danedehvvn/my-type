package com.example.backend.service;

import com.example.backend.model.dto.ReportDto;
import com.example.backend.model.entity.Comment;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Report;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.enums.ReportTargetType;
import com.example.backend.model.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final Long REPORTER_ID = 1L;
    private static final Long REPORTED_ID = 2L;
    private static final Long ADMIN_ID = 3L;
    private static final Long REPORT_ID = 10L;
    private static final Long COMMENT_ID = 7L;

    @Mock
    private ReportRepository reportRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private ProfileRepository profileRepository;
    @Mock
    private BlockService blockService;
    @Mock
    private NotificationService notificationService;
    @InjectMocks
    private ReportService reportService;

    private static Member member(Long id, MemberRole role) {
        Member member = Member.create(id + "@test.com", "pw", "회원" + id, "회원" + id, "FEMALE",
                LocalDate.of(1999, 1, 1), "0100000000" + id);
        ReflectionTestUtils.setField(member, "id", id);
        member.updateRole(role);
        return member;
    }

    private static Report report(ReportStatus status) {
        return Report.builder().id(REPORT_ID).status(status).build();
    }

    private static ReportDto commentReport(String targetId) {
        return new ReportDto(ReportTargetType.COMMENT, targetId, "욕설·비방", null);
    }

    private static void assertStatus(HttpStatus expected, Runnable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }

    private Member stubComment(Long writerId) {
        Member writer = member(writerId, MemberRole.USER);
        when(commentRepository.findById(COMMENT_ID))
                .thenReturn(Optional.of(Comment.builder().id(COMMENT_ID).member(writer).build()));
        return writer;
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RESOLVED", "REJECTED"})
    void 접수된_신고를_처리하면_처리자와_처리일이_남는다(ReportStatus status) {
        Member admin = member(ADMIN_ID, MemberRole.ADMIN);
        Report report = report(ReportStatus.RECEIVED);
        when(memberRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(reportRepository.findWithLockById(REPORT_ID)).thenReturn(Optional.of(report));

        assertSame(report, reportService.updateStatus(REPORT_ID, ADMIN_ID, status));

        assertEquals(status, report.getStatus());
        assertSame(admin, report.getHandler());
        assertNotNull(report.getHandledAt());
        verify(notificationService).notifyReportResult(report);
    }

    @ParameterizedTest
    @EnumSource(value = ReportStatus.class, names = {"RESOLVED", "REJECTED"})
    void 이미_처리한_신고는_다시_바꿀_수_없다(ReportStatus handled) {
        Report report = report(handled);
        when(memberRepository.findById(ADMIN_ID)).thenReturn(Optional.of(member(ADMIN_ID, MemberRole.ADMIN)));
        when(reportRepository.findWithLockById(REPORT_ID)).thenReturn(Optional.of(report));

        assertStatus(HttpStatus.CONFLICT, () -> reportService.updateStatus(REPORT_ID, ADMIN_ID, ReportStatus.RESOLVED));
        assertStatus(HttpStatus.CONFLICT, () -> reportService.updateStatus(REPORT_ID, ADMIN_ID, ReportStatus.REJECTED));

        assertEquals(handled, report.getStatus());
        assertNull(report.getHandler());
        verifyNoInteractions(notificationService);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = ReportStatus.class, names = "RECEIVED")
    void 접수_상태로는_바꿀_수_없다(ReportStatus status) {
        assertStatus(HttpStatus.BAD_REQUEST, () -> reportService.updateStatus(REPORT_ID, ADMIN_ID, status));
        verifyNoInteractions(reportRepository);
    }

    @Test
    void DB에서_활성_관리자가_아니면_처리할_수_없다() {
        Member withdrawnAdmin = member(ADMIN_ID, MemberRole.ADMIN);
        withdrawnAdmin.withdraw();
        when(memberRepository.findById(ADMIN_ID)).thenReturn(
                Optional.empty(), Optional.of(member(ADMIN_ID, MemberRole.USER)), Optional.of(withdrawnAdmin));

        for (int i = 0; i < 3; i++) {
            assertStatus(HttpStatus.FORBIDDEN,
                    () -> reportService.updateStatus(REPORT_ID, ADMIN_ID, ReportStatus.RESOLVED));
        }
        verifyNoInteractions(reportRepository);
    }

    @Test
    void 없는_신고는_처리할_수_없다() {
        when(memberRepository.findById(ADMIN_ID)).thenReturn(Optional.of(member(ADMIN_ID, MemberRole.ADMIN)));
        when(reportRepository.findWithLockById(REPORT_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> reportService.updateStatus(REPORT_ID, ADMIN_ID, ReportStatus.RESOLVED));
    }

    @Test
    void 신고하면_대상_ID를_숫자로_저장하고_상대를_차단한다() {
        Member writer = stubComment(REPORTED_ID);

        reportService.save(commentReport("007"), REPORTER_ID);

        ArgumentCaptor<Report> saved = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(saved.capture());
        assertEquals("7", saved.getValue().getTargetId());
        assertEquals(ReportStatus.RECEIVED, saved.getValue().getStatus());
        assertSame(writer, saved.getValue().getReportedMember());
        verify(blockService).blockByReport(REPORTER_ID, writer);
    }

    @Test
    void 같은_대상은_ID_형식을_바꿔도_다시_신고할_수_없다() {
        stubComment(REPORTED_ID);
        when(reportRepository.existsByReporter_IdAndTargetTypeAndTargetId(REPORTER_ID, ReportTargetType.COMMENT, "7"))
                .thenReturn(true);

        assertStatus(HttpStatus.CONFLICT, () -> reportService.save(commentReport("7"), REPORTER_ID));
        assertStatus(HttpStatus.CONFLICT, () -> reportService.save(commentReport("007"), REPORTER_ID));
        verify(reportRepository, never()).save(any());
        verifyNoInteractions(blockService);
    }

    @Test
    void 본인은_신고할_수_없다() {
        stubComment(REPORTER_ID);

        assertStatus(HttpStatus.BAD_REQUEST, () -> reportService.save(commentReport("7"), REPORTER_ID));
        verify(reportRepository, never()).save(any());
    }

    @Test
    void 삭제된_댓글은_신고할_수_없다() {
        when(commentRepository.findById(COMMENT_ID)).thenReturn(Optional.of(Comment.builder()
                .member(member(REPORTED_ID, MemberRole.USER)).deletedAt(LocalDateTime.now()).build()));

        assertStatus(HttpStatus.NOT_FOUND, () -> reportService.save(commentReport("7"), REPORTER_ID));
        verify(reportRepository, never()).save(any());
    }

    @Test
    void 입력값이_잘못되면_400() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> reportService.save(commentReport("abc"), REPORTER_ID));
        assertStatus(HttpStatus.BAD_REQUEST, () -> reportService.save(commentReport(" "), REPORTER_ID));
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> reportService.save(new ReportDto(null, "7", "사유", null), REPORTER_ID));
        assertStatus(HttpStatus.BAD_REQUEST,
                () -> reportService.save(new ReportDto(ReportTargetType.COMMENT, "7", "가".repeat(31), null), REPORTER_ID));
        verifyNoInteractions(reportRepository);
    }
}
