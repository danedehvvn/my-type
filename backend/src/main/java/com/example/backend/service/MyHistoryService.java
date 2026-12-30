package com.example.backend.service;

import com.example.backend.model.dto.MyReportDto;
import com.example.backend.model.dto.MyRestrictionDto;
import com.example.backend.model.repository.MemberRestrictionRepository;
import com.example.backend.model.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyHistoryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ReportRepository reportRepository;
    private final MemberRestrictionRepository memberRestrictionRepository;

    public List<MyReportDto> getReports(Long memberId, int pageNumber, int pageSize) {
        PageRequest pageRequest = pageRequest(pageNumber, pageSize).withSort(Sort.by("id").descending());
        return reportRepository.findByReporter_Id(memberId, pageRequest).getContent().stream()
                .map(MyReportDto::from)
                .toList();
    }

    public List<MyRestrictionDto> getRestrictions(Long memberId, int pageNumber, int pageSize) {
        LocalDateTime now = LocalDateTime.now();
        return memberRestrictionRepository.findByMember_IdOrderByIdDesc(memberId, pageRequest(pageNumber, pageSize))
                .getContent().stream()
                .map(restriction -> MyRestrictionDto.from(restriction, now))
                .toList();
    }

    private static PageRequest pageRequest(int pageNumber, int pageSize) {
        if (pageNumber < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 번호는 0 이상이어야 합니다.");
        if (pageSize <= 0 || pageSize > MAX_PAGE_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 크기는 1 ~ 100 사이여야 합니다.");
        return PageRequest.of(pageNumber, pageSize);
    }
}
