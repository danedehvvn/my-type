package com.example.backend.controller;


import com.example.backend.security.ApiResponse;
import com.example.backend.model.dto.TagResponseDto;
import com.example.backend.model.enums.TagType;
import com.example.backend.service.TagService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    // GET /api/tags?type=INTEREST -> 관심사 / type=CHARM -> 매력
    @GetMapping
    public ApiResponse<List<TagResponseDto>> findAll(
            @RequestParam(name = "type", required = false) TagType type
    ) {
        return ApiResponse.success("태그 목록 조회 성공", tagService.findAll(type));
    }
}
