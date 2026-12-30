package com.example.backend.service;

import com.example.backend.model.dto.host.HostApplicationDto;
import com.example.backend.model.dto.host.HostRatingDto;
import com.example.backend.model.dto.host.HostReviewDto;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class HostService {
    private static final Set<VerifyType> REQUIRED_VERIFICATIONS = Set.of(VerifyType.PHONE, VerifyType.REGION);

    private final long RATING_DELAY = 60_000L;
    private final int RATING_REQUEST_DELAY = 3;

    private final HostRepository hostRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    private final PostRepository postRepository;
    private final HostRatingRepository hostRatingRepository;
    private final ParticipationRepository participationRepository;
    private final VerificationService verificationService;
    private final VerificationRepository verificationRepository;

    public HostService(HostRepository hostRepository,
                       MemberRepository memberRepository, NotificationService notificationService, PostRepository postRepository,
                       HostRatingRepository hostRatingRepository, ParticipationRepository participationRepository,
                       VerificationService verificationService,
                       VerificationRepository verificationRepository) {
        this.hostRepository = hostRepository;
        this.memberRepository = memberRepository;
        this.notificationService = notificationService;
        this.postRepository = postRepository;
        this.hostRatingRepository = hostRatingRepository;
        this.participationRepository = participationRepository;
        this.verificationRepository = verificationRepository;
        this.verificationService = verificationService;
    }

    @Scheduled(fixedDelay = RATING_DELAY)
    @Transactional
    public void requestRatings() {
        LocalDateTime to = LocalDateTime.now().minusHours(RATING_REQUEST_DELAY);
        participationRepository.findRatingRequestTargets(to.minusDays(1), to)
                .forEach(p -> notificationService.notifyRateRequest(p.getMember(), p.getPost()));
    }

    @Transactional
    public HostApplicationDto apply(Long memberId, String introduction) {
        if (introduction != null && introduction.length() > 1000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "소개글은 1000자까지만 가능합니다.");

        verificationService.validateHostVerified(memberId);

        Optional<HostApplication> existing = hostRepository.findByMemberId(memberId);
        if (existing.isPresent()) {
            HostApplication application = existing.get();
            if (application.getStatus() != HostApplicationStatus.REJECTED)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 신청된 계정입니다.");

            application.updater()
                    .introduction(introduction)
                    .status(HostApplicationStatus.PENDING)
                    .reviewer(null)
                    .rejectReason(null)
                    .reviewedAt(null);

            notificationService.notifyHostApply(application);
            return HostApplicationDto.from(application);
        }

        // 기존에 없던 경우
        HostApplication application = HostApplication.builder()
                .member(memberRepository.getReferenceById(memberId))
                .introduction(introduction)
                .status(HostApplicationStatus.PENDING).build();

        hostRepository.save(application);
        notificationService.notifyHostApply(application);
        return HostApplicationDto.from(application);
    }

    @Transactional(readOnly = true)
    public Page<HostReviewDto> findAll(int page, int size) {
        Page<HostApplication> applications = hostRepository.findAll(PageRequest.of(page, size));
        Map<Long, Set<VerifyType>> verified = findVerifiedTypes(
                applications.getContent().stream().map(a -> a.getMember().getId()).toList());
        return applications.map(a -> HostReviewDto.from(a, verified.getOrDefault(a.getMember().getId(), Set.of())));
    }

    @Transactional(readOnly = true)
    public HostReviewDto findById(Long applicationId) {
        HostApplication application = hostRepository.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 신청은 없습니다."));
        return HostReviewDto.from(application, findVerifiedTypes(application));
    }

    @Transactional(readOnly = true)
    public HostApplicationDto findByMemberId(Long memberId) {
        HostApplication application = hostRepository.findByMemberId(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 사용자의 신청이 없습니다."));
        return HostApplicationDto.from(application);
    }

    @Transactional
    public HostReviewDto approve(Long applicationId, Long reviewerId) {
        return review(applicationId, reviewerId, HostApplicationStatus.APPROVED, null);
    }

    @Transactional
    public HostReviewDto reject(Long applicationId, Long reviewerId, String rejectReason) {
        if (!StringUtils.hasText(rejectReason) || rejectReason.length() > 300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "거절 사유를 적절하게 입력해주세요.");

        return review(applicationId, reviewerId, HostApplicationStatus.REJECTED, rejectReason);
    }

    private HostReviewDto review(Long applicationId, Long reviewerId,
                                 HostApplicationStatus status, String rejectReason) {
        HostApplication application = hostRepository.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 신청은 없습니다."));

        if (application.getStatus() != HostApplicationStatus.PENDING)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "대기 상태의 요청만 리뷰 가능합니다.");

        Member reviewer = memberRepository.findById(reviewerId)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                .filter(m -> m.getRole() == MemberRole.ADMIN)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "관리자만 처리할 수 있습니다."));

        Set<VerifyType> verifiedTypes = findVerifiedTypes(application);
        if (status == HostApplicationStatus.APPROVED) validateVerified(verifiedTypes);

        application.updater()
                .reviewer(reviewer)
                .status(status)
                .reviewedAt(LocalDateTime.now())
                .rejectReason(rejectReason);

        notificationService.notifyHostResult(application);

        return HostReviewDto.from(application, verifiedTypes);
    }

    private void validateVerified(Set<VerifyType> verifiedTypes) {
        if (verifiedTypes.containsAll(REQUIRED_VERIFICATIONS)) return;

        String missing = !verifiedTypes.contains(VerifyType.PHONE) && !verifiedTypes.contains(VerifyType.REGION)
                ? "휴대폰 인증과 동네 인증"
                : verifiedTypes.contains(VerifyType.PHONE) ? "동네 인증" : "휴대폰 인증";
        throw new ResponseStatusException(HttpStatus.CONFLICT, "신청자가 " + missing + "을 마쳐야 승인할 수 있습니다.");
    }

    private Set<VerifyType> findVerifiedTypes(HostApplication application) {
        Long memberId = application.getMember().getId();
        return findVerifiedTypes(List.of(memberId)).getOrDefault(memberId, Set.of());
    }

    private Map<Long, Set<VerifyType>> findVerifiedTypes(List<Long> memberIds) {
        return verificationRepository.findByMember_IdInAndVerifyTypeInAndStatus(
                        memberIds, REQUIRED_VERIFICATIONS, VerificationStatus.VERIFIED).stream()
                .collect(Collectors.groupingBy(v -> v.getMember().getId(),
                        Collectors.mapping(Verification::getVerifyType, Collectors.toSet())));
    }

    @Transactional
    public void validatePayable(Long memberId) {
        getApproved(memberId);
    }

    @Transactional
    public void activateHost(Long memberId, Subscription subscription) {
        HostApplication application = getApproved(memberId);
        application.updater().subscription(subscription);

        memberRepository.grantHost(memberId);
    }

    private HostApplication getApproved(Long memberId) {
        return hostRepository.findByMemberId(memberId)
                .filter(a -> a.getStatus() == HostApplicationStatus.APPROVED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "주선자 승인 후 결제할 수 있습니다."));
    }

    // Host Rating 기능 -----------------------------------------------------

    @Transactional
    public void rateHost(Long memberId, Long postId, HostRatingDto dto) {
        Member rater = memberRepository.findById(memberId)
                .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 사용자가 없습니다."));

        Post post = postRepository.findById(postId)
                .filter(p -> p.getMatchType() == MatchType.MEETING)
                .filter(p -> p.getStatus() != PostStatus.CANCELLED)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "해당 게시물이 없습니다."));

        if (post.getMeetAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "미팅 이전에는 평가할 수 없습니다.");
        }

        participationRepository.findByPost_IdAndMember_Id(postId, memberId)
                .filter(p -> p.getStatus() == ParticipationStatus.ACCEPTED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "해당 게시물의 참여자가 아닙니다."));

        if (hostRatingRepository.existsByPost_IdAndRater_Id(postId, memberId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 평가한 미팅입니다.");
        }

        if (dto.score() < 1 || dto.score() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "점수는 1에서 5점 사이만 줄 수 있습니다.");
        }

        if (dto.comment() != null && dto.comment().length() > 300) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "300자 이하로 작성하셔야 합니다.");
        }

        HostRating rating = HostRating.builder()
                .post(post)
                .rater(rater)
                .ratee(post.getMember())
                .score(dto.score())
                .comment(StringUtils.hasText(dto.comment()) ? dto.comment().strip() : null)
                .build();

        hostRatingRepository.save(rating);
    }

    @Transactional(readOnly = true)
    public Page<HostRatingDto> findRatingByRateeId(Long rateeId, int page, int size) {
        memberRepository.findById(rateeId)
                .filter(m -> m.getRole() != MemberRole.USER)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "주선자만 조회해야 합니다."));

        Pageable pageable = PageRequest.of(page, size);
        return hostRatingRepository.findByRatee_IdAndCommentIsNotNullOrderByIdDesc(rateeId, pageable)
                .map(HostRatingDto::from);
    }

    @Transactional(readOnly = true)
    public List<Long> findRatedPostIds(Long raterId) {
        return hostRatingRepository.findRatedPostById(raterId)
                .stream().map(Post::getId).toList();
    }
}
