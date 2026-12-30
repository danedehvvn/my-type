package com.example.backend.model.enums;

public enum TermsType {

    PRIVACY("1.0"), // 개인정보 수집 동의
    SERVICE("1.0"), // 이용 약관 동의
    LOCATION("1.0"), // 동네 인증 : 위치 이용 동의
    PHONE("1.0"), // 휴대폰 인증 : 전화번호 이용 동의
    SELFIE("1.0"); // 사진 인증 : 셀카 이용 동의

    private final String version;

    TermsType(String version) {
        this.version = version;
    }

    public String getVersion() {
        return version;
    }
}
