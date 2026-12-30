package com.example.backend.service;

import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Profile;
import com.example.backend.model.entity.ProfileImage;
import com.example.backend.model.repository.ProfileImageRepository;
import com.example.backend.model.repository.ProfileRepository;
import com.example.backend.model.enums.ImageType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileImageServiceTest {

    @Mock
    private ProfileRepository profiles;

    @Mock
    private ProfileImageRepository images;

    @Mock
    private ProfileAccessService access;

    @Mock
    private ImageProcessingService processor;

    @Mock
    private LocalImageStorageService storage;

    @Mock
    private ImageCleanupService files;

    @InjectMocks
    private ProfileImageService imageService;

    private Profile profile;

    @BeforeEach
    void setUp() {
        profile = Profile.builder().build();

        lenient().when(profiles.findByMemberIdForUpdate(1L))
                .thenReturn(Optional.of(profile));
    }

    // 1. 최대 사진 등록 개수 검증
    @Test
    void 사진_30장_등록시_추가등록을_거부한다() {

        when(images.countByMember_Id(1L))
                .thenReturn(30L);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.upload(1L, null, false)
        );

        assertEquals(409, exception.getStatusCode().value());

        verifyNoInteractions(storage);
    }

    // 2. 다른 회원의 사진을 대표 사진으로 설정하는 경우
    @Test
    void 다른회원의_사진은_대표사진으로_지정할수없다() {

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.setRepresentative(1L, 2L)
        );

        assertEquals(404, exception.getStatusCode().value());
    }

    // 3. 다른 회원의 사진을 삭제하는 경우
    @Test
    void 다른회원의_사진은_삭제할수없다() {

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.delete(1L, 2L)
        );

        assertEquals(404, exception.getStatusCode().value());

        verifyNoInteractions(files);
    }

    // 4. 마지막 사진 삭제 검증
    @Test
    void 마지막_사진은_삭제할수없다() {

        profile.setRepresentativeImageId(2L);

        ProfileImage image = ProfileImage.builder()
                .id(2L)
                .build();

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.of(image));

        when(images.countByMember_Id(1L))
                .thenReturn(1L);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.delete(1L, 2L)
        );

        assertEquals(409, exception.getStatusCode().value());

        verify(images, never()).delete(image);
        verifyNoInteractions(files);
    }

    // 5. 대표 사진 삭제 검증
    @Test
    void 대표사진은_변경하기전까지_삭제할수없다() {

        profile.setRepresentativeImageId(2L);

        ProfileImage image = ProfileImage.builder()
                .id(2L)
                .build();

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.of(image));

        when(images.countByMember_Id(1L))
                .thenReturn(2L);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.delete(1L, 2L)
        );

        assertEquals(409, exception.getStatusCode().value());

        verify(images, never()).delete(image);
        verifyNoInteractions(files);
    }

    // 6. 일반 사진 삭제 검증
    @Test
    void 대표사진이_아닌_사진은_삭제할수있다() {

        profile.setRepresentativeImageId(1L);

        ProfileImage image = ProfileImage.builder()
                .id(2L)
                .imageUrl("test-image.jpg")
                .build();

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.of(image));

        when(images.countByMember_Id(1L))
                .thenReturn(2L);

        assertDoesNotThrow(
                () -> imageService.delete(1L, 2L)
        );

        verify(images).delete(image);
        verify(files).removeAfterCommit(ImageType.PROFILE, "test-image.jpg" );

        assertEquals(1L, profile.getRepresentativeImageId());
    }

    // 7. 최초 등록한 사진을 대표 사진으로 자동 지정
    @Test
    void 최초_등록사진은_대표사진으로_자동지정된다()
            throws IOException {

        Member member = mock(Member.class);

        when(member.getId()).thenReturn(1L);

        profile.setMember(member);

        MockMultipartFile file = new MockMultipartFile(
                "image",
                "test.jpg",
                "image/jpeg",
                new byte[]{1, 2, 3}
        );

        byte[] processedBytes = {4, 5, 6};

        ImageProcessingService.ProcessedImage processed =
                mock(ImageProcessingService.ProcessedImage.class);

        when(processed.bytes()).thenReturn(processedBytes);
        when(processed.extension()).thenReturn("jpg");

        when(processor.process(file)).thenReturn(processed);

        when(storage.save(ImageType.PROFILE, processedBytes, "jpg"))
                .thenReturn("test-image.jpg");

        when(images.countByMember_Id(1L))
                .thenReturn(0L);

        ProfileImage savedImage = ProfileImage.builder()
                .id(2L)
                .member(member)
                .imageUrl("test-image.jpg")
                .build();

        when(images.saveAndFlush(any(ProfileImage.class)))
                .thenReturn(savedImage);

        imageService.upload(1L, file, false);

        assertEquals(2L, profile.getRepresentativeImageId());

        verify(files).removeOnRollback(ImageType.PROFILE, "test-image.jpg");
    }

    @Test
    void 프로필_이미지_조회시_읽기_잠금을_사용한다()
            throws IOException {

        profile.setRepresentativeImageId(2L);

        ProfileImage image = ProfileImage.builder()
                .id(2L)
                .imageUrl("test-image.jpg")
                .build();

        when(profiles.findByMemberIdForImageRead(1L))
                .thenReturn(Optional.of(profile));

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.of(image));

        byte[] bytes = {1, 2, 3};

        when(storage.read(ImageType.PROFILE, "test-image.jpg"))
                .thenReturn(bytes);

        ProfileImageService.ImageContent result =
                imageService.readVisible(1L, 1L, 2L);

        assertArrayEquals(bytes, result.bytes());
        assertEquals("image/jpeg", result.contentType());

        var order = inOrder(profiles, access, images, storage);

        order.verify(profiles).findByMemberIdForImageRead(1L);
        order.verify(access).validateCanView(1L, 1L);
        order.verify(images).findByIdAndMember_Id(2L, 1L);
        order.verify(storage).read(ImageType.PROFILE, "test-image.jpg");
    }

    @Test
    void 비회원은_프로필_이미지_읽기_잠금을_획득하지_않는다() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.readVisible(null, 1L, 2L)
        );

        assertEquals(401, exception.getStatusCode().value());

        verifyNoInteractions(profiles, images, storage);
    }

    @Test
    void 삭제된_프로필_이미지를_조회하면_404를_반환한다() {

        profile.setRepresentativeImageId(2L);

        when(profiles.findByMemberIdForImageRead(1L))
                .thenReturn(Optional.of(profile));

        when(images.findByIdAndMember_Id(2L, 1L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> imageService.readVisible(1L, 1L, 2L)
        );

        assertEquals(404, exception.getStatusCode().value());

        verifyNoInteractions(storage);
    }
}