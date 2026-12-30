package com.example.backend.service;

import com.example.backend.model.entity.MemberAgreement;
import com.example.backend.model.enums.TermsType;
import com.example.backend.model.repository.MemberAgreementRepository;
import com.example.backend.model.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgreementService {

    private final MemberAgreementRepository memberAgreementRepository;
    private final MemberRepository memberRepository;

    // 지금 버전의 약관에 동의했는지 (약관 버전이 올라가면 다시 동의를 받는다)
    public boolean isAgreed(Long memberId, TermsType termsType) {
        return memberAgreementRepository.
                existsByMember_IdAndTermsTypeAndTermsVersion(memberId, termsType, termsType.getVersion());
    }

    // 동의 저장 : 이미 동의했으면 그대로 둔다
    @Transactional
    public void agree(Long memberId, TermsType termsType) {
        if (isAgreed(memberId, termsType)) return;

        memberAgreementRepository.save(
                MemberAgreement.create(memberRepository.getReferenceById(memberId), termsType));
    }

    // 동의하지 않았으면 개인정보를 쓰기 전에 막는다
    public void validateAgreed(Long memberId, TermsType termsType) {
        if (!isAgreed(memberId, termsType)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "개인정보 이용에 동의 해야 인증할 수 있습니다.");
        }
    }
}
