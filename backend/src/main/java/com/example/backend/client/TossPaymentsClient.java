package com.example.backend.client;

import com.example.backend.model.dto.payment.TossCancelRequestDto;
import com.example.backend.model.dto.payment.TossConfirmRequestDto;
import com.example.backend.model.dto.payment.TossConfirmResponseDto;
import com.example.backend.model.dto.payment.TossErrorResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Slf4j
@Component
public class TossPaymentsClient {

    private static final String BASE_URL = "https://api.tosspayments.com";
    private static final String CONFIRM_PATH = "/v1/payments/confirm";
    private static final String CANCEL_PATH= "/v1/payments/{paymentsKey}/cancel";
    private static final String ALREADY_CANCELED = "ALREADY_CANCELED_PAYMENT";

    private final RestClient restClient;
    private final boolean keyConfigured;

    public TossPaymentsClient(
            @Value("${toss.payments.secret-key}") String secretKey
    ) {
        this.keyConfigured = !secretKey.isBlank(); // 토스 인증 방식 : 시크릿키 -> base64로 인코딩
        String encoded = Base64.getEncoder()
                .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
        this.restClient = RestClient.builder()
                .baseUrl(BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + encoded) // 인증헤더
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /**
     * 토스에 결제 승인을 요청한다. 실패 시 토스 에러 코드를 로그로 남기고 400으로 변환한다.
     * 시크릿 키와 paymentKey는 로그에 남기지 않는다.
     */
    public TossConfirmResponseDto confirm(String paymentKey, String orderId, int amount) {
        if (!keyConfigured) {
            log.error("[토스] 시크릿 키가 설정되지 않음 orderId={}", orderId);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "결제 키가 설정되지 않았습니다.");
        }
        try {
            return restClient.post()
                    .uri(CONFIRM_PATH)
                    .body(new TossConfirmRequestDto(paymentKey, orderId, amount))
                    .retrieve()
                    .body(TossConfirmResponseDto.class);
        } catch (RestClientResponseException e) {
            // 토스가 실패할 경우 -> 사용자에게 메세지 전달
            TossErrorResponseDto error = e.getResponseBodyAs(TossErrorResponseDto.class);
            log.error("[토스-승인실패] orderId={} status={} code={} message={}",
                    orderId, e.getStatusCode().value(),
                    error != null ? error.code() : "-", error != null ? error.message() : "-");
            String reason = (error != null) ? error.message() : "결제 승인에 실패했습니다.";
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
        }
    }

    public void cancel(String paymentKey, String orderNo, String reason) {
        if (!keyConfigured) {
            log.error("[토스] 시크릿 키가 설정되지 않음 orderId={}", orderNo);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "결제 키가 설정되지 않았습니다.");
        }
        try {
            restClient.post()
                    .uri(CANCEL_PATH, paymentKey)
                    .header("Idempotency-Key", "CANCEL_" + orderNo)
                    .body(new TossCancelRequestDto(reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            TossErrorResponseDto error = e.getResponseBodyAs(TossErrorResponseDto.class);
            if (error != null && ALREADY_CANCELED.equals(error.code())) {
                log.info("[토스-취소] 이미 취소된 결제 orderId={}", orderNo);
                return;
            }
            log.error("[토스-취소실패] orderId={} status={} code={} message={}",
                    orderNo, e.getStatusCode().value(),
                    error != null ? error.code() : "-", error != null ? error.message() : "-");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "결제 취소에 실패했습니다.");
        }
    }
}
