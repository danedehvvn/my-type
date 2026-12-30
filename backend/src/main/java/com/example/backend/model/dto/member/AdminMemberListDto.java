package com.example.backend.model.dto.member;

import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.AdminMemberStatus;
import com.example.backend.model.enums.MemberRole;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AdminMemberListDto(Long id, String email, String nickname, String name, LocalDate birthDate,
                                 String gender, MemberRole role, AdminMemberStatus status, LocalDateTime createdAt) {

    public static AdminMemberListDto from(Member member, boolean suspended) {
        return new AdminMemberListDto(member.getId(), member.getEmail(), member.getNickname(), member.getName(),
                member.getBirthDate(), member.getGender(), member.getRole(),
                AdminMemberStatus.of(member.getStatus(), suspended), member.getCreatedAt());
    }
}
