package com.example.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentSettlementScheduler {

    private static final String REFUND_REASON = "참가 신청 거절·취소에 따른 참가비 환불";

    private final PaymentService paymentService;

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul") // 시간 설정 (매일 오전 9시)
    public void settleAndRefund() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime before = now.toLocalDate().atStartOfDay();

        int refunded = 0, failed = 0;
        for (Long paymentId : paymentService.findRefundDueIds(before)) {
            try {
                paymentService.refund(paymentId, REFUND_REASON);
                refunded++;
            } catch (RuntimeException e) {
                failed++;
                log.error("[참가비-환불실패] paymentId={} 내일 다시 시도", paymentId);
            }
        }

        int settled = paymentService.settleDue(before, now);
        log.info("[참가비-정산] 환불 {}건, 환불 실패 {}건, 정산 {}건", refunded, failed, settled);
    }
}