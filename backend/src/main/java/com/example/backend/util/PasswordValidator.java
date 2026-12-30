package com.example.backend.util;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.regex.Pattern;

public final class PasswordValidator {

    private static final Pattern RULE = Pattern.compile("(?=.*[A-Za-z])(?=.*[0-9])[\\x21-\\x7E]{8,64}");

    private PasswordValidator() {
    }

    public static void validate(String password) {
        if (password == null || !RULE.matcher(password).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "비밀번호는 영문과 숫자를 포함해 8~64자로 입력해 주세요. 공백과 한글은 사용할 수 없습니다.");
        }
    }
}
