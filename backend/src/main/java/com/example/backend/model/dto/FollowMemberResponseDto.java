package com.example.backend.model.dto;

import com.example.backend.model.entity.Member;

public record FollowMemberResponseDto(
        Long memberId,
        String nickname
) {

    // 엔티티 -> DTO 변환
    public static FollowMemberResponseDto from(Member member) {
        return new FollowMemberResponseDto(member.getId(), member.getNickname());
    }
}
