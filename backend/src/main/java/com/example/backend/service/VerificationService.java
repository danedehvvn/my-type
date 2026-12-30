package com.example.backend.service;

import com.example.backend.model.dto.PhoneConfirmationRequestDto;
import com.example.backend.model.dto.verification.RegionVerifyRequestDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;

import java.util.List;

public interface VerificationService {
    // 동네 인증 : 좌표로 동네를 확인해서 저장 (다시 하면 덮어쓴다)
    VerificationResponseDto verifyRegion(Long memberId, RegionVerifyRequestDto request);

    // 내 동네 인증 정보
    VerificationResponseDto findRegion(Long memberId);

    // 휴대폰 인증번호 받기 : 가입할 때 등록한 번호로 보낸ㄴ다
    void sendPhoneCode(Long memberId);

    // 휴대폰 인증번호 확인
    VerificationResponseDto confirmPhone(Long memberId, PhoneConfirmationRequestDto request);

    // 내 휴대폰 인증 정보
    VerificationResponseDto findPhone(Long memberId);

    // 관리자용 : 회원이 마친 휴대폰/동네 인증 (안 한 인증은 빠진다)
    List<VerificationResponseDto> findHostVerifications(Long memberId);

    // 주선자 자격 확인 : 휴대폰 / 동네 인증을 모두 마치지 않았으면 막는다
    void validateHostVerified(Long memberId);
}
