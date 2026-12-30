package com.example.backend.model.dto.member;

/** 이메일 찾기 결과. 이메일은 일부를 가려서 내려간다. */
public record FindEmailResponseDto(String email) {
}
