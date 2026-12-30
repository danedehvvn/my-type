package com.example.backend.model.dto.member;


import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MemberEditDto {

    private String currentPassword;
    private String password;
    private String nickname;
}
