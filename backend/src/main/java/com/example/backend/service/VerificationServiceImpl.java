package com.example.backend.service;

import com.example.backend.client.KakaoLocalClient;
import com.example.backend.client.SmsSender;
import com.example.backend.model.dto.PhoneConfirmationRequestDto;
import com.example.backend.model.dto.verification.RegionVerifyRequestDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.TermsType;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.VerificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class VerificationServiceImpl implements VerificationService {

    private static final String CODE_PREFIX = "sms:code:";
    private static final String TRY_PREFIX = "sms:try:";
    private static final String COOLDOWN_PREFIX = "sms:cool:";
    private static final Duration CODE_TTL = Duration.ofMinutes(3);
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private static final int MAX_TRIES = 5;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final List<VerifyType> HOST_REQUIRED = List.of(VerifyType.PHONE, VerifyType.REGION);

    private final VerificationRepository verificationRepository;
    private final MemberRepository memberRepository;
    private final KakaoLocalClient kakaoLocalClient;
    private final SmsSender smsSender;
    private final StringRedisTemplate redisTemplate;
    private final AgreementService agreementService;

    @Autowired
    public VerificationServiceImpl(VerificationRepository verificationRepository,
                                   MemberRepository memberRepository,
                                   KakaoLocalClient kakaoLocalClient,
                                   SmsSender smsSender,
                                   StringRedisTemplate redisTemplate,
                                   AgreementService agreementService) {
        this.verificationRepository = verificationRepository;
        this.memberRepository = memberRepository;
        this.kakaoLocalClient = kakaoLocalClient;
        this.smsSender = smsSender;
        this.redisTemplate = redisTemplate;
        this.agreementService = agreementService;
    }

    // 외부 API를 기다리는 동안 DB 커넥션을 잡지 않도록 일부로 @Transactional 을 붙이지 않는다
    @Override
    public VerificationResponseDto verifyRegion(Long memberId, RegionVerifyRequestDto request) {

        agreementService.validateAgreed(memberId, TermsType.LOCATION);

        if (request.latitude() == null || request.longitude() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "위치 정보가 없습니다.");
        }

        double latitude = request.latitude();
        double longitude = request.longitude();

        // 대한민국 밖 좌표는 카카오에 묻기 전에 거른다
        if (latitude < 33 || latitude > 39 || longitude < 124 || longitude > 132) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "국내 위치만 인증할 수 있습니다.");
        }

        // 1. 카카오로 동네 이름 확인
        String regionName = kakaoLocalClient.findRegionName(latitude, longitude);

        // 2. 저장 : 이미 인증했으면 같은 줄을 덮어쓴다
        Member member = findMember(memberId);
        return saveVerified(member, VerifyType.REGION, regionName);
    }

    @Override
    @Transactional
    public VerificationResponseDto findRegion(Long memberId) {
        return find(memberId, VerifyType.REGION);
    }

    @Override
    public void sendPhoneCode(Long memberId) {

        agreementService.validateAgreed(memberId, TermsType.PHONE);

        Member member = findMember(memberId);

        // 1분에 한 번만 보낼 수 있다 (키가 이미 있으면 setIfAbsent = false)
        Boolean first = redisTemplate.opsForValue().setIfAbsent(COOLDOWN_PREFIX + memberId, "1", COOLDOWN);

        if (!Boolean.TRUE.equals(first)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "1분 후에 다시 요청해 주세요.");
        }

        // 6자리 인증번호 (000000 ~ 999999), 새로 받으면 틀린 횟수도 초기화
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        redisTemplate.opsForValue().set(CODE_PREFIX + memberId, code, CODE_TTL);
        redisTemplate.delete(TRY_PREFIX + memberId);

        smsSender.send(member.getPhone(), "[취향저격] 인증번호 " + code + " (3분 안에 입력해 주세요)");
    }

    @Override
    public VerificationResponseDto confirmPhone(Long memberId, PhoneConfirmationRequestDto request) {
        if (request.code() == null || request.code().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증번호를 입력해 주세요.");
        }

        String saved = redisTemplate.opsForValue().get(CODE_PREFIX + memberId);
        if (saved == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증번호가 만료됐습니다. 다시 요청해 주세요.");
        }

        // 틀리면 횟수를 세고, 5번 틀리면 인증번호를 버린다
        if (!saved.equals(request.code().trim())) {
            Long tries = redisTemplate.opsForValue().increment(TRY_PREFIX + memberId);
            redisTemplate.expire(TRY_PREFIX + memberId, CODE_TTL);
            if (tries != null && tries >= MAX_TRIES) {
                redisTemplate.delete(List.of(CODE_PREFIX + memberId, TRY_PREFIX + memberId));
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS, "입력 횟수를 초과했습니다. 인증번호를 다시 요청해 주세요");
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "인증번호가 일치하지 않습니다. (" + tries + "/" + MAX_TRIES + ")");
        }

        // 맞으면 인증번호는 바로 지운다 (같은 번호로 두 번 인증 불가)
        redisTemplate.delete(List.of(CODE_PREFIX + memberId, TRY_PREFIX + memberId));

        Member member = findMember(memberId);
        return saveVerified(member, VerifyType.PHONE, member.getPhone());
    }

    @Override
    @Transactional(readOnly = true)
    public VerificationResponseDto findPhone(Long memberId) {
        return find(memberId, VerifyType.PHONE);
    }

    private Member findMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<VerificationResponseDto> findHostVerifications(Long memberId) {
        return verificationRepository
                .findByMember_IdAndVerifyTypeInAndStatus(memberId, HOST_REQUIRED, VerificationStatus.VERIFIED)
                .stream()
                .map(VerificationResponseDto::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public void validateHostVerified(Long memberId) {
        // 회원당 인증 종류별로 한 줄이라 개수만 비교하면 된다
        if (findHostVerifications(memberId).size() < HOST_REQUIRED.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "휴대폰 인증과 동네 인증을 모두 마쳐야 합니다.");
        }
    }

    // 인증 성공 저장 : 이미 인증한 적이 있으면 같은 줄을 덮어쓴다
    private VerificationResponseDto saveVerified(Member member, VerifyType verifyType, String value) {
        Verification verification = verificationRepository
                .findByMember_IdAndVerifyType(member.getId(), verifyType)
                .orElseGet(() -> Verification.builder()
                        .member(member)
                        .verifyType(verifyType)
                        .build());

        verification.setStatus(VerificationStatus.VERIFIED);
        verification.setVerifiedValue(value);
        verification.setVerifiedAt(LocalDateTime.now());

        return VerificationResponseDto.from(verificationRepository.save(verification));
    }

    private VerificationResponseDto find(Long memberId, VerifyType verifyType) {
        return verificationRepository.findByMember_IdAndVerifyType(memberId, verifyType)
                .map(VerificationResponseDto::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "인증 내역이 없습니다."));
    }
}
