package com.example.backend.config;


import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.security.JwtAuthenticationFilter;
import com.example.backend.security.JwtProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@EnableWebSecurity
@Configuration
public class SecurityConfig {

    private final JwtProvider jwtProvider;
    private final StringRedisTemplate redisTemplate;


    @Autowired
    public SecurityConfig(JwtProvider jwtProvider, StringRedisTemplate redisTemplate) {
        this.jwtProvider = jwtProvider;
        this.redisTemplate = redisTemplate;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, MemberRestrictionRepository restrictions) {

        http
                .formLogin(form -> form.disable())
                .csrf(csrf -> csrf.spa())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/signup", "/find-account", "/api/auth/**", "/css/**", "/js/**", "/images/**",
                                "/favicon.ico", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/posts/*/comment", "/api/tags", "/api/posts/*", "/api/posts/*/likes", "/api/posts").permitAll()
                        .requestMatchers(HttpMethod.GET, "/posts/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/posts/*/image").permitAll()
                        .requestMatchers("/admin", "/admin/**", "/api/admin", "/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) -> {
                            if (request.getRequestURI().startsWith("/api/")) {
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "로그인이 필요합니다.");
                            } else {
                                response.sendRedirect(buildLoginRedirectUrl(request));
                            }
                        })
                        .accessDeniedHandler((request, response, e) -> {
                            if (request.getRequestURI().startsWith("/api/")) {
                                writeError(response, HttpServletResponse.SC_FORBIDDEN, "접근 권한이 없습니다.");
                            } else {
                                response.sendRedirect("/");
                            }
                        }))
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider, redisTemplate, restrictions),
                        UsernamePasswordAuthenticationFilter.class);


        return http.build();
    }

    private String buildLoginRedirectUrl(HttpServletRequest request) {
        String target = request.getRequestURI();
        String query = request.getQueryString();
        if (query != null) {
            target += "?" + query;
        }
        return "/login?redirect=" + URLEncoder.encode(target, StandardCharsets.UTF_8);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"success\": false, \"message\":\"" + message + "\", \"data\":null}");
    }

}
