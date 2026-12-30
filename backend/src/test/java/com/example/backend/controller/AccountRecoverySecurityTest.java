package com.example.backend.controller;

import com.example.backend.config.SecurityConfig;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.controller.view.MemberController;
import com.example.backend.model.dto.member.FindEmailResponseDto;
import com.example.backend.security.CookieManager;
import com.example.backend.security.JwtProvider;
import com.example.backend.service.AccountRecoveryService;
import com.example.backend.service.AuthService;
import com.example.backend.service.MemberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AuthController.class, MemberController.class})
@Import({SecurityConfig.class, JwtProvider.class, CookieManager.class})
@TestPropertySource(properties = "jwt.secret=dGVzdC1vbmx5LXNlY3JldC10ZXN0LW9ubHktc2VjcmV0LTEyMzQ1Ng==")
class AccountRecoverySecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private AccountRecoveryService accountRecoveryService;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private MemberService memberService;
    @MockitoBean
    private StringRedisTemplate redisTemplate;
    @MockitoBean
    private MemberRestrictionRepository restrictions;

    @ParameterizedTest
    @ValueSource(strings = {"find-email/code", "find-email/confirm", "reset-password/code", "reset-password/confirm"})
    void 로그인_없이_호출할_수_있지만_CSRF_토큰은_필요하다(String path) throws Exception {
        mockMvc.perform(post("/api/auth/" + path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(accountRecoveryService);

        mockMvc.perform(post("/api/auth/" + path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void 가린_이메일을_응답한다() throws Exception {
        when(accountRecoveryService.findEmail(any())).thenReturn(new FindEmailResponseDto("ya***@test.com"));

        mockMvc.perform(post("/api/auth/find-email/confirm").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"홍길동\"}"))
                .andExpect(jsonPath("$.data.email").value("ya***@test.com"));
    }

    @Test
    void 로그인_화면에서_찾기_화면으로_이동할_수_있다() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/find-account\"")));
        mockMvc.perform(get("/find-account"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"passwordForm\"")));
    }
}
