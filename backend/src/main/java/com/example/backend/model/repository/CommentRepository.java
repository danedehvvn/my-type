package com.example.backend.model.repository;

import com.example.backend.model.entity.Comment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    // member 를 fetch join 해서 닉네임 조회 시 N+1 방지
    @EntityGraph(attributePaths = "member")
    List<Comment> findByPostIdOrderByCreatedAtDescIdDesc(Long postId);

    long countByMember_IdAndDeletedAtIsNull(Long memberId);
}
