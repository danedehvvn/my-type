package com.example.backend.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// 실제 문자를 보내지 않고 서버 로그에 찍는다, 실제 발송이 필요해지면 이 클래스만 솔라피 등으로 바꾼다
@Slf4j
@Component
public class SmsSender {

    public void send(String phone, String text) {
        log.info("[SMS] to = {}, text = {}", phone, text);
    }
}
