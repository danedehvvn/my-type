package com.example.backend.model.entity;

import com.example.backend.model.enums.TagType;
import jakarta.persistence.*;
import lombok.*;

// 관심사, 매력 태그 (tags 테이블)
@Entity
@Table(name = "tags")
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Setter
@ToString
@Builder
public class Tag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "tag_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TagType tagType;

    @Column(nullable = false, length = 50)
    private String name;
}
