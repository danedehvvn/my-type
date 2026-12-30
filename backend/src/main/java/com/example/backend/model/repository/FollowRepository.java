package com.example.backend.model.repository;

import com.example.backend.model.entity.Follow;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FollowRepository extends JpaRepository<Follow, Long> {

    // 팔로우 상태 확인
    boolean existsByFollower_IdAndFollowing_Id(Long followerId, Long followingId);

    // 언팔로우 할 행 찾기(삭제)
    Optional<Follow> findByFollower_IdAndFollowing_Id(Long followerId, Long followingId);

    // 팔로워/팔로잉 수
    long countByFollowing_Id(Long memberId);
    long countByFollower_Id(Long memberId);

    // 팔로워 목록
    @EntityGraph(attributePaths = "follower")
    List<Follow> findAllByFollowing_IdOrderByCreatedAtDesc(Long memberId);

    // 팔로잉 목록
    @EntityGraph(attributePaths = "following")
    List<Follow> findAllByFollower_IdOrderByCreatedAtDesc(Long memberId);
}
