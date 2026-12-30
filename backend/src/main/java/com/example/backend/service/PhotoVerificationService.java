package com.example.backend.service;

// 사진 인증 : 회원이 셀카를 내면 관리자가 대표 사진과 비교해서 승인/반려한다
// verifiedValue 에는 대기 중이면 셀카 파일명, 승인되면 확인한 대표 사진 번호를 넣는다

import com.example.backend.model.dto.verification.PhotoVerificationDto;
import com.example.backend.model.dto.verification.VerificationResponseDto;
import com.example.backend.model.entity.Profile;
import com.example.backend.model.entity.Verification;
import com.example.backend.model.enums.TermsType;
import com.example.backend.model.enums.VerificationStatus;
import com.example.backend.model.enums.VerifyType;
import com.example.backend.model.repository.ProfileRepository;
import com.example.backend.model.repository.VerificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Isolation;
import com.example.backend.model.enums.ImageType;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoVerificationService {

    private final VerificationRepository verificationRepository;
    private final ProfileRepository profileRepository;
    private final ImageProcessingService imageProcessor;
    private final LocalImageStorageService imageStorage;
    private final ImageCleanupService imageCleanup;
    private final AgreementService agreementService;

    // 사진 인증 신청
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VerificationResponseDto apply(Long memberId,
                                         MultipartFile selfie) {

        agreementService.validateAgreed(memberId, TermsType.SELFIE);

        // 신청 버튼을 연달아 눌러도 하나만 처리되도록 프로필을 잠근다
        Profile profile = profileRepository.findByMemberIdForUpdate(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "프로필이 없습니다."));

        if (profile.getRepresentativeImageId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "대표 사진을 먼저 등록해 주세요.");
        }

        Verification verification = verificationRepository
                .findByMember_IdAndVerifyType(memberId, VerifyType.PHOTO)
                .orElse(null);

        if (verification == null) {
            verification = Verification.builder()
                    .member(profile.getMember())
                    .verifyType(VerifyType.PHOTO)
                    .build();
        } else if (verification.getStatus() == VerificationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 확인 중인 신청이 있습니다.");
        }

        verification.setStatus(VerificationStatus.PENDING);
        verification.setVerifiedValue(saveSelfie(selfie));
        verification.setVerifiedAt(null);
        return toDto(verificationRepository.save(verification));
    }

    // 내 사진 인증 상태 : 승인 받은 뒤 대표 사진을 바꾸면 인증 전으로 본다
    public VerificationResponseDto findMine(Long memberId) {
        return verificationRepository.findByMember_IdAndVerifyType(memberId, VerifyType.PHOTO)
                .filter(v -> v.getStatus() != VerificationStatus.VERIFIED || v.getVerifiedValue().equals(String.valueOf(findRepresentativeImageId(memberId))))
                .map(this::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "인증 내역이 없습니다."));
    }

    // 관리자 : 확인할 신청 목록
    public List<PhotoVerificationDto> findPending() {
        return verificationRepository.findPendingPhotos();
    }

    // 관리자 : 셀카 보기
    public ProfileImageService.ImageContent readSelfie(Long verificationId) {
        String key = findPending(verificationId).getVerifiedValue();

        try {
            return new ProfileImageService.ImageContent(imageStorage.read(ImageType.VERIFICATION, key),
                    key.endsWith(".png") ? "image/png" : "image/jpeg"
            );
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "사진을 불러올 수 없습니다.", e);
        }
    }

    // 관리자 : 승인, imageId 는 관리자가 화면에서 본 대표 사진 번호
    @Transactional
    public void approve(Long verificationId, Long imageId) {

        // 프로필 잠금 후 인증 내역 잠금
        Profile profile = lockOwnerProfile(verificationId);
        Verification verification = lockPending(verificationId);

        // 관리자가 확인한 대표 사진과 현재 대표 사진 비교
        if (imageId == null
                || !imageId.equals(profile.getRepresentativeImageId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "대표 사진이 바뀌었습니다. 새로고침 후 다시 확인해 주세요."
            );
        }

        finish(
                verification,
                VerificationStatus.VERIFIED,
                String.valueOf(imageId),
                LocalDateTime.now()
        );
    }

    // 관리자 : 반려
    @Transactional
    public void reject(Long verificationId) {
        lockOwnerProfile(verificationId);
        Verification verification = lockPending(verificationId);
        finish(verification, VerificationStatus.REJECTED, null, null);
    }

    // 회원 탈퇴 : 사진 인증 내역과 확인 대기 중인 셀카를 지운다
    @Transactional
    public void deleteByMember(Long memberId) {
        // 신청, 승인, 반려와 겹치지 않도록 프로필을 먼저 잠근다
        profileRepository.findByMemberIdForUpdate(memberId);

        verificationRepository.findByMember_IdAndVerifyType(memberId, VerifyType.PHOTO)
                .ifPresent(verification -> {
                    // 셀카 파일은 대기 중일 때만 남아 있다
                    if (verification.getStatus() == VerificationStatus.PENDING) {
                        imageCleanup.removeAfterCommit(ImageType.VERIFICATION, verification.getVerifiedValue());
                    }

                    verificationRepository.delete(verification);
                });
    }

    // 확인이 끝난 셀카는 더 필요 없으므로 지운다
    private void finish(Verification verification, VerificationStatus status, String value, LocalDateTime verifiedAt) {
        imageCleanup.removeAfterCommit(ImageType.VERIFICATION, verification.getVerifiedValue());
        verification.setStatus(status);
        verification.setVerifiedValue(value);
        verification.setVerifiedAt(verifiedAt);
    }

    private String saveSelfie(MultipartFile selfie) {

        ImageProcessingService.ProcessedImage image = imageProcessor.process(selfie);
        String key;

        // 1. 인증 이미지 파일 저장
        try {
            key = imageStorage.save(ImageType.VERIFICATION, image.bytes(), image.extension());
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "사진을 저장 할 수 없습니다.", e);
        }

        // 2. DB 롤백 시 신규 파일 정리 예약
        try {
            imageCleanup.removeOnRollback(ImageType.VERIFICATION, key);
        } catch (RuntimeException e) {

            // 정리 예약 자체가 실패하면 저장된 파일을 정리한다.
            imageCleanup.removeOrRetry(ImageType.VERIFICATION, key);
            throw e;
        }

        return key;
    }

    private Verification findPending(Long verificationId) {
        return verificationRepository.findById(verificationId)
                .filter(v -> v.getVerifyType() == VerifyType.PHOTO
                        && v.getStatus() == VerificationStatus.PENDING)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "확인 중인 신청이 아닙니다."));
    }

    private Long findRepresentativeImageId(Long memberId) {
        return profileRepository.findByMember_Id(memberId)
                .map(Profile::getRepresentativeImageId)
                .orElse(null);
    }

    // 셀카 파일명이 밖으로 나가지 않도록 verifiedValue 는 비운다
    private VerificationResponseDto toDto(Verification v) {
        return new VerificationResponseDto(v.getVerifyType(), v.getStatus(), null, v.getVerifiedAt());
    }

    // 인증 신청자의 프로필 조회 및 잠금
    private Profile lockOwnerProfile(Long verificationId) {
        Long memberId = verificationRepository.findOwnerId(verificationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "인증 내역이 없습니다."
                ));

        return profileRepository.findByMemberIdForUpdate(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "프로필이 없습니다."
                ));
    }

    // 인증 내역 잠금 및 대기 상태 검증
    private Verification lockPending(Long verificationId) {
        return verificationRepository.findByIdForUpdate(verificationId)
                .filter(v -> v.getVerifyType() == VerifyType.PHOTO
                        && v.getStatus() == VerificationStatus.PENDING)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "확인 중인 신청이 아닙니다."
                ));
    }
}
