package com.example.backend.service;

import com.example.backend.model.dto.profile.ProfileImageResponseDto;
import com.example.backend.model.dto.profile.ProfileImagesResponseDto;
import com.example.backend.model.entity.Profile;
import com.example.backend.model.entity.ProfileImage;
import com.example.backend.model.repository.ProfileImageRepository;
import com.example.backend.model.repository.ProfileRepository;
import com.example.backend.model.enums.ImageType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileImageService {

    private static final int MAX_IMAGES = 30;

    private final ProfileRepository profiles;
    private final ProfileImageRepository images;
    private final ProfileAccessService access;
    private final ImageProcessingService processor;
    private final LocalImageStorageService storage;
    private final ImageCleanupService files;

    // 사진 등록
    @Transactional
    public ProfileImageResponseDto upload(
            Long memberId,
            MultipartFile file,
            boolean representative
    ) {

        // 1. 이미지 검증 및 가공 (잠금 전에 끝낸다)
        ImageProcessingService.ProcessedImage processed =
                processor.process(file);

        // 2. 프로필 조회 및 잠금
        Profile profile = lockProfile(memberId);

        // 3. 사진 최대 등록 개수 검증
        long count = images.countByMember_Id(memberId);

        if (count >= MAX_IMAGES) {

            throw conflict(
                    "사진은 최대 30장까지 등록할 수 있습니다."
            );
        }

        // 4. 최초 사진 또는 대표 사진 지정 요청 처리
        return save(
                profile,
                processed,
                representative
                        || profile.getRepresentativeImageId() == null
        );
    }

    // 회원가입 시 최초 사진 등록
    @Transactional(propagation = Propagation.MANDATORY)
    public void registerFirstPhoto(Long memberId, MultipartFile file) {

        // 이미지 검증 및 가공 (잠금 전에 끝낸다)
        ImageProcessingService.ProcessedImage processed =
                processor.process(file);

        Profile profile = lockProfile(memberId);

        if (profile.getRepresentativeImageId() != null
                || images.countByMember_Id(memberId) != 0) {

            throw conflict("이미 사진이 등록되어 있습니다.");
        }

        // 최초 사진을 대표 사진으로 등록
        save(profile, processed, true);
    }

    // 대표 사진 변경
    @Transactional
    public ProfileImageResponseDto setRepresentative(
            Long memberId,
            Long imageId
    ) {

        // 1. 프로필 조회 및 잠금
        Profile profile = lockProfile(memberId);

        // 2. 본인이 등록한 사진인지 확인
        ProfileImage image = findOwned(memberId, imageId);

        // 3. 대표 사진 ID 변경
        profile.setRepresentativeImageId(image.getId());

        // 4. 변경 결과 반환
        return toDto(profile, image);
    }

    // 개별 사진 삭제
    @Transactional
    public void delete(Long memberId, Long imageId) {

        // 1. 프로필 조회 및 잠금
        Profile profile = lockProfile(memberId);

        // 2. 사진 소유자 확인
        ProfileImage image = findOwned(memberId, imageId);

        // 3. 마지막 사진 삭제 방지
        if (images.countByMember_Id(memberId) <= 1) {

            throw conflict("마지막 사진은 삭제할 수 없습니다.");
        }

        // 4. 대표 사진 삭제 방지
        if (Objects.equals(
                profile.getRepresentativeImageId(), imageId)) {

            throw conflict(
                    "다른 사진을 대표 사진으로 지정한 뒤 삭제하세요."
            );
        }

        // 5. DB 사진 정보 삭제
        images.delete(image);

        // 6. 커밋 성공 이후 실제 이미지 파일 삭제
        files.removeAfterCommit(ImageType.PROFILE, image.getImageUrl());
    }

    // 회원 탈퇴 시 전체 사진 삭제
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAllByMember(Long memberId) {

        // 1. 프로필 조회 및 잠금
        Profile profile = profiles
                .findByMemberIdForUpdate(memberId)
                .orElse(null);

        // 2. 대표 사진 참조 해제
        if (profile != null) {

            profile.setRepresentativeImageId(null);

            profiles.flush();
        }

        // 3. 회원의 현재 사진 전체 잠금 조회
        List<ProfileImage> memberImages =
                images.findAllByMemberIdForUpdate(memberId);

        // 4. DB 사진 정보 전체 삭제
        images.deleteAll(memberImages);

        // 5. 커밋 성공 이후 실제 파일 삭제
        for (ProfileImage image : memberImages) {
            files.removeAfterCommit(ImageType.PROFILE, image.getImageUrl());
        }
    }

    // 공개 범위에 따른 사진 목록 조회
    public ProfileImagesResponseDto findVisible(
            Long viewerId,
            Long memberId
    ) {

        // 1. 조회 권한 및 차단 여부 확인
        access.validateCanView(viewerId, memberId);

        // 2. 프로필 조회
        Profile profile = findProfile(memberId);

        // 3. 갤러리 조회 권한 확인
        boolean gallery = access.canViewGallery(
                viewerId, memberId
        );

        List<ProfileImage> visible;

        if (gallery) {

            // 전체 사진 조회
            visible = images
                    .findAllByMember_IdOrderByCreatedAtAscIdAsc(
                            memberId
                    );

        } else if (profile.getRepresentativeImageId() != null) {

            // 대표 사진만 조회
            visible = images.findByIdAndMember_Id(
                    profile.getRepresentativeImageId(),
                    memberId
            ).stream().toList();

        } else {

            visible = List.of();
        }

        // 4. DTO 변환
        return new ProfileImagesResponseDto(
                profile.getRepresentativeImageId(),
                visible.stream()
                        .map(image -> toDto(profile, image))
                        .toList(),
                gallery
        );
    }

    // 이미지 파일 데이터
    public record ImageContent(
            byte[] bytes,
            String contentType
    ) {
    }

    // 실제 이미지 파일 조회
// 실제 이미지 파일 조회
    @Transactional
    public ImageContent readVisible(Long viewerId, Long memberId, Long imageId) {

        // 1. 로그인 여부 확인
        if (viewerId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        // 2. 프로필 조회 및 읽기 잠금
        Profile profile = profiles.findByMemberIdForImageRead(memberId)
                .orElseThrow(this::notFound);

        // 3. 조회 권한 및 양방향 차단 확인
        access.validateCanView(viewerId, memberId);

        // 4. 대표 사진이 아닌 경우 갤러리 접근 권한 확인
        if (!Objects.equals(
                profile.getRepresentativeImageId(), imageId)

                && !access.canViewGallery(viewerId, memberId)) {

            throw notFound();
        }

        // 5. 해당 회원의 사진인지 확인
        ProfileImage image = findOwned(memberId, imageId);

        try {

            // 6. 실제 이미지 데이터 반환
            return new ImageContent(
                    storage.read(ImageType.PROFILE, image.getImageUrl()),

                    image.getImageUrl().endsWith(".png")
                            ? "image/png"
                            : "image/jpeg"
            );

        } catch (NoSuchFileException e) {

            throw notFound();

        } catch (IOException e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "사진을 불러올 수 없습니다.",
                    e
            );
        }
    }

    // 가공된 이미지 저장
    private ProfileImageResponseDto save(
            Profile profile,
            ImageProcessingService.ProcessedImage processed,
            boolean representative
    ) {

        String key;

        // 1. 실제 파일 저장
        try {

            key = storage.save(
                    ImageType.PROFILE,
                    processed.bytes(),
                    processed.extension()
            );

        } catch (IOException e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "사진을 저장할 수 없습니다.",
                    e
            );
        }

        // 2. DB 롤백 발생 시 저장된 파일 정리 예약
        try {

            files.removeOnRollback(ImageType.PROFILE, key);

        } catch (RuntimeException e) {

            files.removeOrRetry(ImageType.PROFILE, key);

            throw e;
        }

        // 3. DB 사진 정보 저장
        ProfileImage image = images.saveAndFlush(
                ProfileImage.builder()
                        .member(profile.getMember())
                        .imageUrl(key)
                        .build()
        );

        // 4. 대표 사진 지정
        if (representative) {

            profile.setRepresentativeImageId(image.getId());
        }

        // 5. DTO 변환 및 반환
        return toDto(profile, image);
    }

    // 프로필 조회 및 잠금
    private Profile lockProfile(Long memberId) {

        if (memberId == null) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        Profile profile = profiles
                .findByMemberIdForUpdate(memberId)
                .orElseThrow(this::notFound);

        access.validateActive(memberId);

        return profile;
    }

    // 일반 프로필 조회
    private Profile findProfile(Long memberId) {

        return profiles.findByMember_Id(memberId)
                .orElseThrow(this::notFound);
    }

    // 본인 소유 사진인지 확인
    private ProfileImage findOwned(
            Long memberId,
            Long imageId
    ) {

        return images.findByIdAndMember_Id(imageId, memberId)
                .orElseThrow(this::notFound);
    }

    // 응답 DTO 변환
    private ProfileImageResponseDto toDto(
            Profile profile,
            ProfileImage image
    ) {

        return new ProfileImageResponseDto(

                image.getId(),

                "/api/profiles/"
                        + profile.getMember().getId()
                        + "/images/"
                        + image.getId()
                        + "/content",

                Objects.equals(
                        profile.getRepresentativeImageId(),
                        image.getId()
                ),

                image.getCreatedAt()
        );
    }

    // 충돌 상황 처리
    private ResponseStatusException conflict(String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }

    // 프로필 또는 사진 조회 실패
    private ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "존재하지 않는 프로필 또는 사진입니다."
        );
    }
}