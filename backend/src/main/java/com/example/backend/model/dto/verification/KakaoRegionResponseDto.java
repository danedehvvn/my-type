package com.example.backend.model.dto.verification;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record KakaoRegionResponseDto(List<Document> documents) {

    // region_type : H = 행정동, B = 법정동
    // region_1depth_name : 시/도 (해외나 바다면 빈 값)
    public record Document(@JsonProperty("region_type") String regionType,
                           @JsonProperty("address_name") String addressName,
                           @JsonProperty("region_1depth_name") String regionDepth1) {
    }
}
