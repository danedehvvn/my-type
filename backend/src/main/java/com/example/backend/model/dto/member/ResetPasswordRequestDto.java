package com.example.backend.model.dto.member;

/** 비밀번호 재설정 요청. 인증번호를 요청할 때는 code 와 newPassword 가 없다. */
public record ResetPasswordRequestDto(String email, String phone, String code, String newPassword) {
}
