package com.example.backend.model.dto.member;

/** 이메일 찾기 요청. 인증번호를 요청할 때는 code 가 없다. */
public record FindEmailRequestDto(String name, String phone, String code) {
}
