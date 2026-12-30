package com.example.backend.model.dto.profile;

import java.util.List;

public record ProfileRequestDto(
        String introduction,
        List<Long> interestTagIds,
        List<Long> charmTagIds
) {
}
