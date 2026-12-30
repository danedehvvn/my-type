package com.example.backend.model.repository;

import com.example.backend.model.entity.Tag;
import com.example.backend.model.enums.TagType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TagRepository extends JpaRepository<Tag, Long> {
    // 관심사만, 매력만 조회
    List<Tag> findByTagType(TagType tagType);
}
