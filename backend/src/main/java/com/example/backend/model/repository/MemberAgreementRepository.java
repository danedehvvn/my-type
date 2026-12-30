package com.example.backend.model.repository;

import com.example.backend.model.entity.MemberAgreement;
import com.example.backend.model.enums.TermsType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberAgreementRepository extends JpaRepository<MemberAgreement, Long> {
    boolean existsByMember_IdAndTermsTypeAndTermsVersion(Long memberId,
                                                         TermsType termsType,
                                                         String termsVersion);
}
