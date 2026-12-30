package com.example.backend.service;

import com.example.backend.model.entity.Tag;
import com.example.backend.model.dto.TagResponseDto;
import com.example.backend.model.enums.TagType;
import com.example.backend.model.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)

public class TagService {

    private final TagRepository tagRepository;

    public List<TagResponseDto> findAll(TagType type) {
        List<Tag> tags = (type == null)
                ? tagRepository.findAll()
                : tagRepository.findByTagType(type);

        return tags.stream()
                .map(TagResponseDto::from)
                .toList();
    }
}
