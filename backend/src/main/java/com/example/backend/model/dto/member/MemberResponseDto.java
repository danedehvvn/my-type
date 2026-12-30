package com.example.backend.model.dto.member;

import com.example.backend.model.entity.Member;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record MemberResponseDto(Long id, String email, String nickname, String name, LocalDate birthDate,
                                String gender, String phone, LocalDateTime createdAt) {

    public static MemberResponseDto from(Member member) {
        return new MemberResponseDto(member.getId(), member.getEmail(), member.getNickname(), member.getName()
                , member.getBirthDate(), member.getGender(), member.getPhone(), member.getCreatedAt());
    }
}
