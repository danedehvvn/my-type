package com.example.backend.model.dto.participation;

import com.example.backend.model.entity.Member;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;

// 신청자 목록 화면용 : 신청자의 성별, 나이, 관심사
public record ApplicantProfileDto(Long memberId,
                                  String gender,
                                  int age,
                                  List<String> interests) {

    public static ApplicantProfileDto from(Member member, List<String> interests) {
        return new ApplicantProfileDto(
                member.getId(),
                member.getGender(),
                Period.between(member.getBirthDate(), LocalDate.now()).getYears(),
                interests
        );
    }
}
