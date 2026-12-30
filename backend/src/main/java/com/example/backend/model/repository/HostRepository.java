package com.example.backend.model.repository;

import com.example.backend.model.entity.HostApplication;
import com.example.backend.model.enums.HostApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface HostRepository extends JpaRepository<HostApplication, Long> {
    Optional<HostApplication> findByMemberId(Long memberId);

    long countByStatus(HostApplicationStatus status);
}
