package com.example.backend.model.dto.member;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MemberSignupDto {

    private String email;
    private String password;
    private String name;
    private String nickname;
    private String gender;
    private LocalDate birthDate;
    private String phone;
    private Boolean termsAgreed;
    private String introduction;
    private List<Long> interestTagIds;
    private List<Long> charmTagIds;

}
