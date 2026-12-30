package com.example.backend.model.repository;

import com.example.backend.model.entity.Report;
import com.example.backend.model.enums.ReportStatus;
import com.example.backend.model.enums.ReportTargetType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;


public interface ReportRepository extends JpaRepository<Report, Long> {

    @Query("""
            select r from Report r
            where (:memberId is null or r.reportedMember.id = :memberId)
              and (:status is null or r.status = :status)
            """)
    Slice<Report> getAllReports(@Param("memberId") Long memberId,
                                @Param("status") ReportStatus status,
                                Pageable pageable);

    Slice<Report> findByReporter_Id(Long reporterId, Pageable pageable);

    long countByStatus(ReportStatus status);

    long countByReportedMember_Id(Long memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Report> findWithLockById(Long id);

    boolean existsByReporter_IdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, String targetId);
}
