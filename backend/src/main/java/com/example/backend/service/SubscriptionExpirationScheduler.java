package com.example.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionExpirationScheduler {

    private static final String EXPIRE_CRON = "* */10 * * * *";
    private static final String ZONE = "Asia/Seoul";

    private final SubscriptionService subscriptionService;

    @Scheduled(cron = EXPIRE_CRON, zone = ZONE)
    public void expireSubscriptions() {
        int expiredCount = subscriptionService.expireOverdue(LocalDateTime.now());
        if (expiredCount > 0) {
            log.info("구독 만료 처리: {}건", expiredCount);
        }
    }
}
