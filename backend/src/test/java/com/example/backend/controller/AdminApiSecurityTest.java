package com.example.backend.controller;

import com.example.backend.config.SecurityConfig;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.controller.view.AdminController;
import com.example.backend.controller.view.MemberController;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.security.CookieManager;
import com.example.backend.security.JwtProvider;
import com.example.backend.service.AdminMemberService;
import com.example.backend.service.AdminService;
import com.example.backend.service.HostService;
import com.example.backend.service.MemberService;
import com.example.backend.service.VerificationService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 관리자 API의 인가 규칙을 실제 JWT 필터까지 거쳐 검증한다. */
@WebMvcTest({AdminApiController.class, HostApiController.class, AdminController.class, MemberController.class})
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=dGVzdC1vbmx5LXNlY3JldC10ZXN0LW9ubHktc2VjcmV0LTEyMzQ1Ng==")
class AdminApiSecurityTest {

    private static final Long MEMBER_ID = 2L;
    private static final Long APPLICATION_ID = 10L;
    private static final Long RESTRICTION_ID = 20L;
    private static final String HOSTS_API = "/api/admin/hosts";
    private static final String MEMBERS_API = "/api/admin/members";
    private static final String RESTRICTIONS_API = "/api/admin/restrictions";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @MockitoBean
    private VerificationService verificationService;
    @MockitoBean
    private HostService hostService;
    @MockitoBean
    private MemberService memberService;
    @MockitoBean
    private AdminMemberService adminMemberService;
    @MockitoBean
    private AdminService adminService;
    @MockitoBean
    private StringRedisTemplate redisTemplate;
    @MockitoBean
    private MemberRestrictionRepository restrictions;

    /** 해당 역할의 회원에게 발급된 access 토큰 쿠키를 만든다. */
    private Cookie tokenOf(MemberRole role) {
        Member member = Member.create("a@test.com", "pw", "회원", "회원", "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-0000");
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        member.updateRole(role);
        return new Cookie(CookieManager.ACCESS_COOKIE, jwtProvider.createAccessToken(member));
    }

    private static MockHttpServletRequestBuilder list(String api) {
        return get(api).param("pageNumber", "0").param("pageSize", "10");
    }

    private static MockHttpServletRequestBuilder approve() {
        return patch(HOSTS_API + "/" + APPLICATION_ID + "/approve");
    }

    private static MockHttpServletRequestBuilder reject() {
        return patch(HOSTS_API + "/" + APPLICATION_ID + "/reject")
                .contentType(MediaType.APPLICATION_JSON).content("{\"rejectReason\":\"사유\"}");
    }

    private static MockHttpServletRequestBuilder lift() {
        return patch(RESTRICTIONS_API + "/" + RESTRICTION_ID + "/lift")
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"소명\"}");
    }

    /** 관리자 요청 전체. 역할 검사보다 CSRF 에 먼저 막히지 않도록 PATCH 에는 토큰을 붙인다. */
    private static List<MockHttpServletRequestBuilder> requests() {
        return List.of(list(HOSTS_API), get(HOSTS_API + "/" + APPLICATION_ID),
                approve().with(csrf()), reject().with(csrf()),
                list(MEMBERS_API), list(RESTRICTIONS_API), lift().with(csrf()));
    }

    @Test
    void 비로그인이면_401() throws Exception {
        for (MockHttpServletRequestBuilder request : requests()) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(hostService, adminMemberService, adminService);
    }

    @ParameterizedTest
    @EnumSource(value = MemberRole.class, names = {"USER", "HOST"})
    void 관리자가_아니면_403(MemberRole role) throws Exception {
        for (MockHttpServletRequestBuilder request : requests()) {
            mockMvc.perform(request.cookie(tokenOf(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("접근 권한이 없습니다."));
        }
        verifyNoInteractions(hostService, adminMemberService, adminService);
    }

    @Test
    void 관리자는_목록을_보고_본인_ID로_처리한다() throws Exception {
        Cookie token = tokenOf(MemberRole.ADMIN);

        for (MockHttpServletRequestBuilder request : requests()) {
            mockMvc.perform(request.cookie(token)).andExpect(status().isOk());
        }

        verify(hostService).approve(APPLICATION_ID, MEMBER_ID);
        verify(hostService).reject(APPLICATION_ID, MEMBER_ID, "사유");
        verify(adminService).getRestrictions(0, 10, null);
        verify(adminService).liftRestriction(RESTRICTION_ID, MEMBER_ID, "소명");
        verify(adminMemberService).getMembers(0, 10, null);
    }

    @Test
    void 검색어를_서비스로_전달한다() throws Exception {
        mockMvc.perform(list(MEMBERS_API).param("keyword", "홍길동").cookie(tokenOf(MemberRole.ADMIN)))
                .andExpect(status().isOk());
        verify(adminMemberService).getMembers(0, 10, "홍길동");
    }

    @ParameterizedTest
    @CsvSource({
            "/admin,/admin/restrictions",
            "/admin/restrictions,/api/admin/restrictions",
            "/admin/members,id=\"keyword\"",
            "/admin/hosts,regionVerified",
            "/mypage/host,휴대폰 인증과 동네 인증을 모두 마치면 신청할 수 있어요"})
    void 바뀐_화면이_열린다(String url, String expected) throws Exception {
        mockMvc.perform(get(url).cookie(tokenOf(MemberRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(expected)));
    }

    @Test
    void 관리자가_아니면_제재_내역_화면을_볼_수_없다() throws Exception {
        mockMvc.perform(get("/admin/restrictions").cookie(tokenOf(MemberRole.USER)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void 관리자라도_CSRF_토큰이_없으면_403() throws Exception {
        mockMvc.perform(approve().cookie(tokenOf(MemberRole.ADMIN)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(hostService);
    }
}
