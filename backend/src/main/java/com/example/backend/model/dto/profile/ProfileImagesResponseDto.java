package com.example.backend.model.dto.profile;

import java.util.List;

public record ProfileImagesResponseDto(
        Long representativeImageId,
        List<ProfileImageResponseDto> images,
        boolean galleryAccessible
) {
}