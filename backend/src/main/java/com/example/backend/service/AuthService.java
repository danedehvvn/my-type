package com.example.backend.service;


import com.example.backend.exception.DuplicateMemberException;
import com.example.backend.exception.InvalidSignupException;
import com.example.backend.model.dto.profile.ProfileRequestDto;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.enums.TermsType;
import com.example.backend.model.repository.MemberAgreementRepository;
import com.example.backend.security.*;
import com.example.backend.model.dto.member.MemberLoginDto;
import com.example.backend.model.dto.member.MemberSignupDto;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.util.PasswordValidator;
import com.example.backend.util.PhoneNumbers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.Period;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final PasswordEncoder passwordEncoder;
    private final MemberRepository memberRepository;
    private final MemberAgreementRepository memberAgreementRepository;
    private final JwtProvider jwtProvider;
    private final TokenManager tokenManager;
    private final ProfileService profileService;
    private final ProfileImageService profileImageService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    private static final int MAX_SIGNUP_IMAGES = 6;

    @Autowired
    public AuthService(PasswordEncoder passwordEncoder, MemberRepository memberRepository, MemberAgreementRepository memberAgreementRepository,
                       JwtProvider jwtProvider, TokenManager tokenManager, ProfileService profileService,
                       ProfileImageService profileImageService, LoginAttemptLimiter loginAttemptLimiter) {
        this.passwordEncoder = passwordEncoder;
        this.memberRepository = memberRepository;
        this.memberAgreementRepository = memberAgreementRepository;
        this.jwtProvider = jwtProvider;
        this.tokenManager = tokenManager;
        this.profileService = profileService;
        this.profileImageService = profileImageService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @Transactional
    public void signup(MemberSignupDto dto, List<MultipartFile> images) {

        if (images == null || images.isEmpty() || images.size() > MAX_SIGNUP_IMAGES) {
            throw new InvalidSignupException("프로필 사진은 1~6장 등록해야 합니다.");
        }

        if (images.stream().anyMatch(image -> image == null || image.isEmpty())) {
            throw new InvalidSignupException("비어 있는 사진은 등록할 수 없습니다.");
        }

        if (!Boolean.TRUE.equals(dto.getTermsAgreed())) {
            throw new InvalidSignupException("필수 약관에 동의해주세요.");
        }

        PasswordValidator.validate(dto.getPassword());

        if (memberRepository.existsByEmail(dto.getEmail())) {
            throw new DuplicateMemberException("이미 사용중인 이메일입니다.");
        }

        if (memberRepository.existsByNickname(dto.getNickname())) {
            throw new DuplicateMemberException("이미 사용 중인 닉네임입니다.");
        }

        String phone = PhoneNumbers.normalize(dto.getPhone());
        if (!PhoneNumbers.isValid(phone)) {
            throw new InvalidSignupException("전화번호 형식이 올바르지 않습니다.");
        }

        if (memberRepository.existsByPhone(phone)) {
            throw new DuplicateMemberException("이미 가입된 전화번호입니다.");
        }

        LocalDate birth = dto.getBirthDate();
        if (birth == null) throw new InvalidSignupException("생년월일을 입력해주세요.");
        int age = Period.between(birth, LocalDate.now()).getYears();
        if (age < 19 || age >= 40) throw new InvalidSignupException("나이는 19세 이상 40세 미만이어야 합니다.");

        String password = passwordEncoder.encode(dto.getPassword());
        Member member = Member.create(dto.getEmail(), password, dto.getName(), dto.getNickname(), dto.getGender(), dto.getBirthDate(), phone);

        memberRepository.save(member);
        // 인증용 동의 (위치, 전화번호, 셀카)는 인증할 때 따로 받는다
        for (TermsType termsType : List.of(TermsType.SERVICE, TermsType.PRIVACY)) {
            MemberAgreement memberAgreement = MemberAgreement.create(member, termsType);
            memberAgreementRepository.save(memberAgreement);
        }

        ProfileRequestDto profileRequest = new ProfileRequestDto(
                dto.getIntroduction(), dto.getInterestTagIds(), dto.getCharmTagIds());
        profileService.createForSignup(member, profileRequest);

        // 최초 사진을 대표 사진으로 등록
        profileImageService.registerFirstPhoto(member.getId(), images.get(0));

        // 나머지 사진을 일반 프로필 사진으로 등록
        for (int i = 1; i < images.size(); i++) {
            profileImageService.upload(member.getId(), images.get(i), false);
        }
    }

    public void isExistsEmail(String email) {
        if (memberRepository.existsByEmail(email)) {
            throw new DuplicateMemberException("이미 존재하는 이메일 입니다.");
        }
    }

    public void isExistsNickname(String nickname) {
        if (memberRepository.existsByNickname(nickname)) {
            throw new DuplicateMemberException("이미 존재하는 닉네임 입니다.");
        }
    }

    public void isExistsPhone(String phone) {
        if (memberRepository.existsByPhone(PhoneNumbers.normalize(phone))) {
            throw new DuplicateMemberException("이미 존재하는 전화번호 입니다.");
        }
    }

    @Transactional
    public TokenResult login(MemberLoginDto dto, String clientIp) {

        loginAttemptLimiter.checkIp(clientIp);

        Member findMember = memberRepository.findByEmail(dto.getEmail()).orElse(null);
        Long memberId = findMember == null ? null : findMember.getId();
        long attempts = loginAttemptLimiter.begin(memberId, dto.getEmail());

        if (findMember == null || dto.getPassword() == null
                || !passwordEncoder.matches(dto.getPassword(), findMember.getPassword())) {
            loginAttemptLimiter.fail(memberId, dto.getEmail(), clientIp, attempts);
            throw new BadCredentialsException(String.format("이메일 또는 비밀번호가 올바르지 않습니다. (%d/%d)",
                    attempts, LoginAttemptLimiter.MAX_ACCOUNT_FAILURES));
        }
        loginAttemptLimiter.succeed(memberId, dto.getEmail());

        if (findMember.getStatus() == MemberStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이미 탈퇴한 회원입니다.");
        }

        return tokenManager.issueTokens(findMember);
    }

    public void logout(String accessToken, String refreshToken) {
        tokenManager.blacklistAccessToken(accessToken);
        if (refreshToken == null || !jwtProvider.isValid(refreshToken)) return;
        Long memberId = Long.valueOf(jwtProvider.parseClaims(refreshToken).getSubject());
        tokenManager.deleteRefreshToken(memberId);
    }

    public TokenResult reissue(String refreshToken) {
        return tokenManager.reissue(refreshToken);
    }


}
