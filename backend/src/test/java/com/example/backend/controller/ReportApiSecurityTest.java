package com.example.backend.controller;

import com.example.backend.config.SecurityConfig;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.controller.view.AdminController;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.security.CookieManager;
import com.example.backend.security.JwtProvider;
import com.example.backend.service.AdminMemberService;
import com.example.backend.service.AdminService;
import com.example.backend.service.ReportService;
import com.example.backend.service.VerificationService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ReportApiController.class, AdminApiController.class, AdminController.class})
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=dGVzdC1vbmx5LXNlY3JldC10ZXN0LW9ubHktc2VjcmV0LTEyMzQ1Ng==")
class ReportApiSecurityTest {

    private static final Long MEMBER_ID = 2L;
    private static final Long REPORT_ID = 10L;
    private static final String REPORTS_API = "/api/admin/reports";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @MockitoBean
    private ReportService reportService;
    @MockitoBean
    private AdminService adminService;
    @MockitoBean
    private AdminMemberService adminMemberService;
    @MockitoBean
    private VerificationService verificationService;
    @MockitoBean
    private StringRedisTemplate redisTemplate;
    @MockitoBean
    private MemberRestrictionRepository restrictions;

    private Cookie tokenOf(MemberRole role) {
        Member member = Member.create("a@test.com", "pw", "회원", "회원", "FEMALE",
                LocalDate.of(1999, 1, 1), "01000000000");
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        member.updateRole(role);
        return new Cookie(CookieManager.ACCESS_COOKIE, jwtProvider.createAccessToken(member));
    }

    private static MockHttpServletRequestBuilder updateStatus(String status) {
        return patch(REPORTS_API + "/" + REPORT_ID).param("status", status).with(csrf());
    }

    private static MockHttpServletRequestBuilder restrict(String path) {
        return post(REPORTS_API + path).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reportId\":10,\"days\":7,\"reason\":\"욕설\"}");
    }

    private static MockHttpServletRequestBuilder createReport() {
        return post("/api/report").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":\"7\",\"reason\":\"욕설\"}");
    }

    private static List<MockHttpServletRequestBuilder> adminRequests() {
        return List.of(
                get(REPORTS_API).param("pageNumber", "0").param("pageSize", "10"),
                get(REPORTS_API + "/" + REPORT_ID),
                updateStatus("RESOLVED"),
                restrict(""), restrict("/message"), restrict("/warning"), restrict("/suspension"),
                get("/api/admin/members/2/warnings"));
    }

    @Test
    void 비로그인이면_신고_접수와_관리_모두_401() throws Exception {
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(createReport()).andExpect(status().isUnauthorized());
        verifyNoInteractions(reportService, adminService);
    }

    @ParameterizedTest
    @EnumSource(value = MemberRole.class, names = {"USER", "HOST"})
    void 관리자가_아니면_신고를_관리할_수_없다(MemberRole role) throws Exception {
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mockMvc.perform(request.cookie(tokenOf(role))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(reportService, adminService);
    }

    @Test
    void 일반_회원은_본인_ID로_신고를_접수한다() throws Exception {
        mockMvc.perform(createReport().cookie(tokenOf(MemberRole.USER))).andExpect(status().isOk());
        verify(reportService).save(any(), eq(MEMBER_ID));
    }

    @Test
    void 관리자는_본인_ID로_신고를_처리하고_제재한다() throws Exception {
        Cookie token = tokenOf(MemberRole.ADMIN);

        mockMvc.perform(updateStatus("REJECTED").cookie(token)).andExpect(status().isOk());
        mockMvc.perform(restrict("/message").cookie(token)).andExpect(status().isOk());
        mockMvc.perform(restrict("/warning").cookie(token)).andExpect(status().isOk());
        mockMvc.perform(restrict("/suspension").cookie(token)).andExpect(status().isOk());
        verify(adminService).warning(MEMBER_ID, REPORT_ID, "욕설");
        verify(adminService).suspension(MEMBER_ID, REPORT_ID, 7, "욕설");

        verify(reportService).updateStatus(REPORT_ID, MEMBER_ID, ReportStatus.REJECTED);
        verify(adminService).messageBlock(MEMBER_ID, REPORT_ID, 7, "욕설");
    }

    @Test
    void 신고_상세_화면에_채팅_제재_입력란이_있다() throws Exception {
        mockMvc.perform(get("/admin/reports/" + REPORT_ID).cookie(tokenOf(MemberRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"restrict\"")))
                .andExpect(content().string(containsString("const REPORT_ID = 10;")));
    }
}
