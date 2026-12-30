package com.example.backend.model.dto.member;

import com.example.backend.model.enums.AdminMemberStatus;
import com.example.backend.model.enums.MemberRole;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
public record AdminMemberDetailDto(Long id, String email, String nickname, String name, LocalDate birthDate,
                                   String gender, String phone, MemberRole role, AdminMemberStatus status,
                                   LocalDateTime createdAt, LocalDateTime deletedAt,
                                   boolean phoneVerified, boolean regionVerified, boolean photoVerified,
                                   long postCount, long commentCount, long meetingCount,
                                   long reportCount, int warningCount, int chatRestrictionCount, int suspensionCount,
                                   LocalDateTime suspendedUntil, LocalDateTime chatRestrictedUntil) {
}
