package com.example.backend.model.entity;


import com.example.backend.model.enums.TermsType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "member_agreements",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_agreement_member_terms_type_terms_version",
                columnNames = {"member_id", "terms_type", "terms_version"})

)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class MemberAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "agreement_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "terms_type", nullable = false)
    private TermsType termsType;

    @Column(name = "terms_version", nullable = false)
    private String termsVersion;

    @Column(nullable = false)
    private Boolean agreed;

    @Column(name = "agreed_at", nullable = false)
    private LocalDateTime agreedAt;

    public static MemberAgreement create(Member member, TermsType termsType) {
        MemberAgreement memberAgreement = new MemberAgreement();
        memberAgreement.member = member;
        memberAgreement.termsVersion = termsType.getVersion();
        memberAgreement.termsType = termsType;
        memberAgreement.agreed = true;
        memberAgreement.agreedAt = LocalDateTime.now();
        return memberAgreement;
    }

}
