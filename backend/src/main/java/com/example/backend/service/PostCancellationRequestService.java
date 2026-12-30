package com.example.backend.service;

import com.example.backend.model.dto.post.PostCancellationRequestDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Participation;
import com.example.backend.model.entity.Post;
import com.example.backend.model.entity.PostCancellationRequest;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PostCancellationRequestService {

    private final PostCancellationRequestRepository cancellationRepository;
    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final ParticipationRepository participationRepository;
    private final PaymentRepository paymentRepository;
    private final NotificationService notificationService;
    private final ChatRoomService chatRoomService;

    // 1. 확정 모임 취소 신청
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PostCancellationRequestDto requestCancellation(Long postId, Long memberId, String reason) {
        Post post = findPostForUpdate(postId);
        Member member = findActiveMember(memberId);

        validateAuthor(post, memberId);
        validateConfirmedMeeting(post);

        if (cancellationRepository.existsByPost_IdAndStatus(
                postId, PostCancellationStatus.PENDING)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 검토 중인 취소 신청이 있습니다."
            );
        }

        PostCancellationRequest request;
        try {
            request = new PostCancellationRequest(post, member, reason);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        request = cancellationRepository.save(request);
        notificationService.notifyPostCancelRequest(request);

        return PostCancellationRequestDto.from(request);
    }

    // 2. 작성자의 최근 취소 신청 조회
    public PostCancellationRequestDto getLatestRequest(Long postId, Long memberId) {
        findActiveMember(memberId);

        Post post = postRepository.findByIdAndDeletedAtIsNull(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,"게시글이 존재하지 않습니다."
                ));

        validateAuthor(post, memberId);

        return cancellationRepository
                .findFirstByPost_IdOrderByIdDesc(postId)
                .map(PostCancellationRequestDto::from)
                .orElse(null);
    }

    // 3. 관리자 취소 신청 목록 조회
    public Page<PostCancellationRequestDto> getRequests(Long adminId, int page, int size) {
        validateAdmin(adminId);

        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "페이지 요청 범위가 올바르지 않습니다."
            );
        }

        return cancellationRepository
                .findAllByOrderByIdDesc(PageRequest.of(page, size))
                .map(PostCancellationRequestDto::from);
    }

    // 4. 관리자 취소 승인
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PostCancellationRequestDto approve(Long requestId, Long adminId) {
        Member admin = validateAdmin(adminId);

        Long postId = findPostId(requestId);
        Post post = findPostForUpdate(postId);

        PostCancellationRequest request =
                findRequestForUpdate(requestId);

        validatePending(request);
        validateConfirmedMeeting(post);

        // 참여 내역 잠금
        List<Participation> participations = participationRepository.findAllForCancellation(postId);

        // 이미 정산 완료된 결제가 있는지 확인
        validatePayment(participations);

        // 게시글 및 신청 상태 변경
        post.cancelPost();
        request.approve(admin);

        LocalDateTime now = LocalDateTime.now();

        // 참여자 상태 변경 및 알림
        for (Participation participation : participations) {

            ParticipationStatus status = participation.getStatus();

            if (status == ParticipationStatus.APPLIED
                    || status == ParticipationStatus.ACCEPTED
                    || status == ParticipationStatus.PAYMENT_PENDING) {

                participation.setStatus(ParticipationStatus.CANCELLED );

                participation.setDecidedAt(now);

                Member receiver = participation.getMember();

                if (!receiver.getId().equals(
                        request.getRequester().getId()) && receiver.getStatus() == MemberStatus.ACTIVE) {

                    notificationService.notifyPostCancellation(receiver, admin, post,
                            "관리자 승인으로 모임이 취소되었습니다."
                    );
                }
            }
        }

        // 신청자 승인 알림
        notificationService.notifyPostCancellation(request.getRequester(), admin, post, "모임 취소 신청이 승인되었습니다.");

        // 기존 채팅방에 취소 안내 메시지 등록
        chatRoomService.notifyConfirmedCancellation(post, admin);

        return PostCancellationRequestDto.from(request);
    }

    // 5. 관리자 취소 거절
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PostCancellationRequestDto reject(Long requestId, Long adminId, String reason) {
        Member admin = validateAdmin(adminId);

        Long postId = findPostId(requestId);
        Post post = findPostForUpdate(postId);

        PostCancellationRequest request = findRequestForUpdate(requestId);

        validatePending(request);

        try {
            request.reject(admin, reason);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        notificationService.notifyPostCancellation(request.getRequester(), admin, post,
                "모임 취소 신청이 거절되었습니다. 신청 결과를 확인해주세요."
        );

        return PostCancellationRequestDto.from(request);
    }

    // 게시글 잠금 조회
    private Post findPostForUpdate(Long postId) {
        return postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "게시글이 존재하지 않습니다."
                ));
    }

    // 취소 신청의 게시글 ID 조회
    private Long findPostId(Long requestId) {
        return cancellationRepository.findPostIdById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "취소 신청이 존재하지 않습니다."
                ));
    }

    // 취소 신청 잠금 조회
    private PostCancellationRequest findRequestForUpdate(
            Long requestId
    ) {
        return cancellationRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "취소 신청이 존재하지 않습니다."
                ));
    }

    // 활성 회원 확인
    private Member findActiveMember(Long memberId) {
        if (memberId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."
            );
        }

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."
                ));

        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "활성 회원만 이용할 수 있습니다."
            );
        }

        return member;
    }

    // 관리자 권한 확인
    private Member validateAdmin(Long adminId) {
        Member member = findActiveMember(adminId);

        if (member.getRole() != MemberRole.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "관리자만 처리할 수 있습니다."
            );
        }

        return member;
    }

    // 게시글 작성자 확인
    private void validateAuthor(Post post, Long memberId) {
        if (!post.getMember().getId().equals(memberId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "게시글 작성자만 이용할 수 있습니다."
            );
        }
    }

    // 확정 모임 여부 확인
    private void validateConfirmedMeeting(Post post) {

        if (post.getStatus() != PostStatus.CLOSED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "모집 마감된 모임만 취소 신청할 수 있습니다."
            );
        }

        if (!chatRoomRepository.existsByPost_Id(post.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "아직 확정된 모임이 아닙니다."
            );
        }

        if (!post.getMeetAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "모임 시간이 이미 지났습니다."
            );
        }
    }

    // 신청 처리 상태 확인
    private void validatePending(PostCancellationRequest request) {
        if (request.getStatus() != PostCancellationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "이미 처리된 취소 신청입니다."
            );
        }
    }

    // 이미 정산된 모임의 취소 승인 방지
    private void validatePayment(List<Participation> participations) {

        List<Long> participationIds = participations.stream()
                .map(Participation::getId)
                .toList();

        if (!participationIds.isEmpty()
                && paymentRepository.existsByParticipationIdInAndStatusIn(
                participationIds,
                List.of(PaymentStatus.SETTLED)
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 정산된 결제가 존재합니다."
            );
        }
    }
}