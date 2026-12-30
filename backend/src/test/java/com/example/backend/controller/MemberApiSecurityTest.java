package com.example.backend.controller;

import com.example.backend.config.SecurityConfig;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.MemberRestriction;
import com.example.backend.model.enums.RestrictionType;
import com.example.backend.security.CookieManager;
import com.example.backend.security.JwtAuthenticationFilter;
import com.example.backend.security.JwtProvider;
import com.example.backend.service.ProfileAccessService;
import com.example.backend.service.ProfileService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 회원 API의 로그인 여부와 탈퇴 회원 토큰 차단을 실제 JWT 필터까지 거쳐 검증한다. */
@WebMvcTest(ProfileController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=dGVzdC1vbmx5LXNlY3JldC10ZXN0LW9ubHktc2VjcmV0LTEyMzQ1Ng==")
class MemberApiSecurityTest {

    private static final Long MEMBER_ID = 2L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @MockitoBean
    private ProfileService profileService;
    @MockitoBean
    private ProfileAccessService profileAccessService;
    @MockitoBean
    private StringRedisTemplate redisTemplate;
    @MockitoBean
    private MemberRestrictionRepository restrictions;

    private static MockHttpServletRequestBuilder createProfile() {
        return post("/api/profiles").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"introduction\":\"소개\"}");
    }

    /** 회원에게 발급된 유효한 access 토큰 쿠키를 만든다. */
    private Cookie token() {
        Member member = Member.create("a@test.com", "pw", "회원", "회원", "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-0000");
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        return new Cookie(CookieManager.ACCESS_COOKIE, jwtProvider.createAccessToken(member));
    }

    @Test
    void 비로그인이면_프로필을_등록할_수_없다() throws Exception {
        mockMvc.perform(createProfile()).andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
    }

    @Test
    void 로그인하면_본인_프로필을_등록한다() throws Exception {
        mockMvc.perform(createProfile().cookie(token())).andExpect(status().isCreated());
        verify(profileService).create(eq(MEMBER_ID), any());
    }

    @Test
    void 정지_중에는_기존_토큰을_거부하고_해제되면_다시_인증한다() throws Exception {
        Cookie issued = token();
        when(restrictions.findFinalRestriction(any(), eq(MEMBER_ID), eq(RestrictionType.SUSPENSION)))
                .thenReturn(Optional.of(new MemberRestriction())).thenReturn(Optional.empty());

        mockMvc.perform(createProfile().cookie(issued)).andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
        mockMvc.perform(createProfile().cookie(issued)).andExpect(status().isCreated());
    }

    @Test
    void 탈퇴한_회원의_토큰은_만료_전이라도_401() throws Exception {
        when(redisTemplate.hasKey(JwtAuthenticationFilter.WITHDRAWN_PREFIX + MEMBER_ID)).thenReturn(true);

        mockMvc.perform(createProfile().cookie(token())).andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
    }
}
