package com.example.backend.security;

import com.example.backend.model.dto.member.MemberResponseDto;

public record TokenResult(String accessToken, String refreshToken, MemberResponseDto user) {
}
