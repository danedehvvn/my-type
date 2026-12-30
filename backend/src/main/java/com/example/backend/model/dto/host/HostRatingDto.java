package com.example.backend.model.dto.host;

import com.example.backend.model.entity.HostRating;

public record HostRatingDto(byte score,
                            String comment) {

    public static HostRatingDto from(HostRating rating) {
        return new HostRatingDto(
                rating.getScore(),
                rating.getComment()
        );
    }
}
