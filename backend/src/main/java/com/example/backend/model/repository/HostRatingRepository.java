package com.example.backend.model.repository;

import com.example.backend.model.dto.host.HostRatingSummaryDto;
import com.example.backend.model.entity.HostRating;
import com.example.backend.model.entity.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HostRatingRepository extends JpaRepository<HostRating, Long> {

    @Query("""
        SELECT COALESCE(AVG(r.score), 0.0), COUNT(r)
        FROM HostRating r
        WHERE r.ratee.id = :rateeId
        """)
    HostRatingSummaryDto findSummaryByRateeId(Long rateeId);

    boolean existsByPost_IdAndRater_Id(Long postId, Long raterId);

    Page<HostRating> findByRatee_IdAndCommentIsNotNullOrderByIdDesc(Long rateeId, Pageable pageable);

    @Query("""
        SELECT r.post FROM HostRating r
        WHERE r.rater.id = :raterId
        """)
    List<Post> findRatedPostById(Long raterId);
}
