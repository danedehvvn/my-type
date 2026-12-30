package com.example.backend.model.repository;

import com.example.backend.model.entity.MemberTag;
import com.example.backend.model.enums.TagType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MemberTagRepository extends JpaRepository<MemberTag, Long> {
    // 회원이 고른 태그 목록 (member 필드 안의 id 로 찾는다)
    List<MemberTag> findByMember_Id(Long memberId);

    // 여러 회원의 태그를 종류별로 한 번에 (신청자 목록 N+1 방지)
    @EntityGraph(attributePaths = "tag")
    List<MemberTag> findByMember_IdInAndTag_TagType(List<Long> memberIds, TagType tagType);
}
