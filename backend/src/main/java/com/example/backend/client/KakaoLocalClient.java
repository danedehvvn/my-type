package com.example.backend.client;

import com.example.backend.model.dto.verification.KakaoRegionResponseDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

@Component
public class KakaoLocalClient {

    private static final String BASE_URL = "https://dapi.kakao.com";
    private static final String REGION_PATH = "/v2/local/geo/coord2regioncode.json";

    private final RestClient restClient;
    private final boolean keyConfigured;

    public KakaoLocalClient(@Value("${kakao.rest-api-key}") String restApiKey) {
        this.keyConfigured = !restApiKey.isBlank();

        // 카카오 응답이 늦어도 3초 넘게 기다리지 않는다
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(3));

        this.restClient = RestClient.builder()
                .baseUrl(BASE_URL)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "KakaoAK " + restApiKey)
                .build();
    }

    // 좌표 -> 행정동 이름 (예: 대구광역시 수성구 수성4가동)
    public String findRegionName(double latitude, double longitude) {
        if (!keyConfigured) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "카카오 API 키가 설정되지 않았습니다");
        }

        KakaoRegionResponseDto response;
        try {
            // 카카오는 x = 경도, y = 위도
            response = restClient.get()
                    .uri(uri -> uri.path(REGION_PATH)
                            .queryParam("x", longitude)
                            .queryParam("y", latitude)
                            .build())
                    .retrieve()
                    .body(KakaoRegionResponseDto.class);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "위치 확인에 실패했습니다. 잠시 후 다시 시도해 주세요");
        }

        if (response == null || response.documents() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "국내 위치만 인증할 수 있습니다.");
        }
        return response.documents().stream()
                // 행정동이면서 시/도가 있는 것만 (해외, 바다는 시/도가 비어있다)
                .filter(document -> "H".equals(document.regionType())
                        && document.regionDepth1() != null
                        && !document.regionDepth1().isBlank())
                .map(KakaoRegionResponseDto.Document::addressName)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "국내 위치만 인증할 수 있습니다."));
    }
}
