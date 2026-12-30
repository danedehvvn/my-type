package com.example.backend.service;

import com.example.backend.model.dto.post.*;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.MemberRole;
import com.example.backend.model.enums.ParticipationStatus;
import com.example.backend.model.enums.PostStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.enums.ImageType;
import com.example.backend.model.repository.ChatRoomRepository;
import com.example.backend.model.enums.MemberStatus;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.NoSuchFileException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class PostService {

    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final PostLikeService postLikeService;
    private final ParticipationRepository participationRepository;
    private final ParticipationService participationService;
    private final BlockService blockService;
    private final ImageProcessingService imageProcessor;
    private final LocalImageStorageService imageStorage;
    private final ImageCleanupService imageCleanup;
    private final SubscriptionService subscriptionService;
    private final ChatRoomRepository chatRoomRepository;
    private final NotificationService notificationService;


    @Autowired
    public PostService(PostRepository postRepository, MemberRepository memberRepository,
                       PostLikeService postLikeService, ParticipationRepository participationRepository,
                       ParticipationService participationService, BlockService blockService,
                       ImageProcessingService imageProcessor, LocalImageStorageService imageStorage,
                       ImageCleanupService imageCleanup, ChatRoomRepository chatRoomRepository,
                       NotificationService notificationService, SubscriptionService subscriptionService) {

        this.postRepository = postRepository;
        this.memberRepository = memberRepository;
        this.postLikeService = postLikeService;
        this.participationRepository = participationRepository;
        this.participationService = participationService;
        this.blockService = blockService;
        this.imageProcessor = imageProcessor;
        this.imageStorage = imageStorage;
        this.imageCleanup = imageCleanup;
        this.chatRoomRepository = chatRoomRepository;
        this.notificationService = notificationService;
        this.subscriptionService = subscriptionService;
    }


    // 게시글 작성 메서드
    @Transactional
    public Long createPost(Long memberId, PostCreateRequestDto request, MultipartFile image) {
        // 이미지 검증 및 가공 (잠금 전에 끝낸다)
        ImageProcessingService.ProcessedImage processed =
                image == null ? null : imageProcessor.process(image);

        // 1. 작성자 조회
        Member member = memberRepository.findWithLockById(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."
                ));
        validateActiveMember(member);

        // 2. 매칭 유형 검증
        if (request.matchType() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "매칭 유형을 선택해 주세요."
            );
        }

        // 매칭이 미팅일 경우, 일반 유저 개설 제한
        if (request.matchType() == MatchType.MEETING && member.getRole() == MemberRole.USER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "주선자만 미팅을 개설할 수 있습니다.");
        }

        // 추가: 소개팅 글은 Basic 이상 구독 회원만 작성 가능 (주선자 상품은 Basic 혜택 포함)
        if (request.matchType() == MatchType.BLIND_DATE && !subscriptionService.hasMemberBenefits(memberId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Basic 이상 구독 회원만 소개팅 글을 작성할 수 있습니다.");
        }

        //3. 모집 인원 검증
        byte maleCapacity = validateCapacity(request.maleCapacity());
        byte femaleCapacity = validateCapacity(request.femaleCapacity());

        validateMatchCapacity(
                request.matchType(), maleCapacity, femaleCapacity
        );

        // 4. 참가비 미 입력시 0원
        int fee = request.fee() == null ? 0 : request.fee();


        // 5. Post Entity 생성
        Post post;

        try {
            post = Post.builder()
                    .member(member)
                    .matchType(request.matchType())
                    .title(request.title())
                    .content(request.content())
                    .meetingPurpose(request.meetingPurpose())
                    .region(request.region())
                    .place(request.place())
                    .meetAt(request.meetAt())
                    .maleCapacity(maleCapacity)
                    .femaleCapacity(femaleCapacity)
                    .fee(fee)
                    .build();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, e.getMessage()
            );
        }

        //6. 선택적으로 게시글 대표 이미지 등록
        changePostImage(post, processed, false);

        //7. 게시글 저장
        Post savedPost = postRepository.save(post);

        //8. 생성된 게시글 ID 반환
        return savedPost.getId();

    }

    // 모집인원 검증 메서드
    private byte validateCapacity(Integer capacity) {
        if (capacity == null || capacity < 0 || capacity > Byte.MAX_VALUE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "모집 인원이 올바르지 않습니다."
            );
        }
        return capacity.byteValue();
    }

    private void validateMatchCapacity(
            MatchType matchType,
            byte maleCapacity,
            byte femaleCapacity
    ) {
        if (matchType == MatchType.BLIND_DATE
                && (maleCapacity != 1 || femaleCapacity != 1)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "소개팅은 남녀 각 1명으로 모집해야 합니다. "
            );
        }
    }

    private void validateAcceptedCapacity(Post post, byte maleCapacity, byte femaleCapacity) {

        long maleAccepted = participationRepository.countByPost_IdAndHostFalseAndStatusAndMember_Gender(
                post.getId(), ParticipationStatus.ACCEPTED, "MALE");

        long femaleAccepted = participationRepository.countByPost_IdAndHostFalseAndStatusAndMember_Gender(
                post.getId(), ParticipationStatus.ACCEPTED, "FEMALE");

        // 소개팅은 작성자도 모집인원에 포함한다.
        if (post.getMatchType() == MatchType.BLIND_DATE) {
            String gender = post.getMember().getGender();

            if ("MALE".equals(gender)) {
                maleAccepted++;
            } else if ("FEMALE".equals(gender)) {
                femaleAccepted++;
            }
        }

        // 수락한 인원보다 적은 정원으로 수정 불가
        if (maleCapacity < maleAccepted || femaleCapacity < femaleAccepted) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 수락한 인원보다 모집 정원을 줄일 수 없습니다."
            );
        }
    }


    // 게시글 조회 메서드
    public Page<PostListResponseDto> getPosts(PostSearchRequestDto request, Pageable pageable, Long memberId) {

        String region = normalizeSearchText(request.region());
        String keyword = normalizeSearchText(request.keyword());
        String category = normalizeSearchText(request.category());

        // 시작일 0시부터 종료일 다음 날 0시 전까지
        LocalDateTime meetFrom = request.dateFrom() == null ? null : request.dateFrom().atStartOfDay();
        LocalDateTime meetTo = request.dateTo() == null ? null : request.dateTo().plusDays(1).atStartOfDay();

        Long authorId = null;

        // 내 게시글 조회 요청인 경우 로그인 회원 ID 사용
        if (Boolean.TRUE.equals(request.mine())) {
            if (memberId == null) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
            }

            authorId = memberId;
        }

        Page<PostListQueryDto> posts = postRepository.searchPostList(
                request.matchType(),
                request.status(),
                region,
                category,
                meetFrom,
                meetTo,
                keyword,
                memberId,
                authorId,
                pageable
        );

        // 게시글별 좋아요 정보 일괄조회
        Map<Long, PostLikeResponseDto> likeInfo = postLikeService.getLikeInfoForPosts(
                        posts.getContent()
                                .stream()
                                .map(PostListQueryDto::postId)
                                .toList(),
                        memberId
                );

        return posts.map(post -> toListResponseDto(post, likeInfo.get(post.postId())));
    }

    // 검색어를 처리하기 위한 메서드.
    private String normalizeSearchText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    // 목록 조회 DTO와 좋아요 정보를 최종 응답 DTO로 변환한다.
    private PostListResponseDto toListResponseDto(
            PostListQueryDto post,
            PostLikeResponseDto likeInfo
    ) {
        return new PostListResponseDto(
                post.postId(),
                post.memberId(),
                post.nickname(),
                post.matchType(),
                post.title(),
                post.region(),
                post.meetAt(),
                post.maleCapacity(),
                post.femaleCapacity(),
                post.status(),
                post.fee(),
                post.viewCount(),
                post.createdAt(),
                post.closedAt(),
                likeInfo.likeCount(),
                likeInfo.liked(),
                toImageUrl(post.postId(), post.imageKey())
        );
    }

    // 상세조회메서드
    @Transactional
    public PostDetailResponseDto getPost(Long postId, Long memberId, boolean view) {

        // 1. 게시글 조회
        Post post = findPost(postId);
        Long authorId = post.getMember().getId();

        // 2. 어느 한쪽이라도 차단했으면 글을 볼 수 없다
        blockService.validateContentVisible(memberId, authorId);

        // 3. 상세 화면 첫 진입이고 작성자가 아닐 때만 조회수 증가
        if (view && !authorId.equals(memberId)) {
            postRepository.increaseViewCount(postId);

            // 증가 쿼리가 영속성 컨텍스트를 비우므로 다시 조회
            post = findPost(postId);
        }

        // 4. 좋아요 정보 조회
        PostLikeResponseDto likeInfo = postLikeService.getLikeInfoForExistingPost(post, memberId);

        // 5. 상세 응답 DTO로 변환
        return toDetailResponseDto(post, likeInfo);
    }


    private Post findPost(Long postId) {

        return postRepository.findByIdAndDeletedAtIsNull(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "게시글이 존재하지 않습니다."));
    }

    // 게시글 조회 및 잠금
    private Post findPostForUpdate(Long postId) {
        return postRepository.findByIdForUpdate(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "게시글이 존재하지 않습니다."));
    }


    private PostDetailResponseDto toDetailResponseDto(Post post, PostLikeResponseDto likeInfo) {

        return new PostDetailResponseDto(
                post.getId(),
                post.getMember().getId(),
                post.getMember().getNickname(),
                post.getMatchType(),
                post.getTitle(),
                post.getContent(),
                post.getMeetingPurpose(),
                post.getRegion(),
                post.getPlace(),
                post.getMeetAt(),
                post.getMaleCapacity(),
                post.getFemaleCapacity(),
                countAccepted(post, "MALE"),
                countAccepted(post, "FEMALE"),
                post.getStatus(),
                post.getFee(),
                post.getViewCount(),
                post.getCreatedAt(),
                post.getUpdatedAt(),
                post.getClosedAt(),
                likeInfo.likeCount(),
                likeInfo.liked(),
                toImageUrl(post.getId(), post.getImageUrl()),
                chatRoomRepository.existsByPost_Id(post.getId())
        );
    }

    private int countAccepted(Post post, String gender) {
        long accepted = participationRepository.countByPost_IdAndHostFalseAndStatusAndMember_Gender(
                post.getId(), ParticipationStatus.ACCEPTED, gender);

        // 소개팅은 주선자 포함 처리
        if (post.getMatchType() == MatchType.BLIND_DATE && gender.equals(post.getMember().getGender())) {
            accepted++;
        }
        return (int) accepted;
    }

    //게시글 수정 메서드
    @Transactional
    public void updatePost(Long postId, Long memberId, PostUpdateRequestDto request, MultipartFile image,
                           boolean removeImage) {

        // 이미지 검증 및 가공 (잠금 전에 끝낸다)
        ImageProcessingService.ProcessedImage processed =
                image == null ? null : imageProcessor.process(image);

        // 1. 기존 게시글 조회
        Post post = findPostForUpdate(postId);

        // 2. 작성자 권한 확인
        validateAuthor(post, memberId);

        // 3. 모집 인원 검증
        byte maleCapacity = validateCapacity(request.maleCapacity());
        byte femaleCapacity = validateCapacity(request.femaleCapacity());

        validateMatchCapacity(
                post.getMatchType(), maleCapacity, femaleCapacity
        );
        if (post.getMaleCapacity() != maleCapacity || post.getFemaleCapacity() != femaleCapacity) {
            validateAcceptedCapacity(post, maleCapacity, femaleCapacity);
        }

        // 4. 참가비 미입력 시 0원
        int fee = request.fee() == null ? 0 : request.fee();

        // 참여 신청 이력이 존재하면 참가비 변경 제한
        if (post.getFee() != fee
                && participationRepository.existsByPost_IdAndHostFalse(postId)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "참여 신청 이력이 존재하는 게시글은 참가비를 변경할 수 없습니다.");
        }

        // 5. 게시글 정보 수정
        try {
            post.updatePost(
                    request.title(),
                    request.content(),
                    request.meetingPurpose(),
                    request.region(),
                    request.place(),
                    request.meetAt(),
                    maleCapacity,
                    femaleCapacity,
                    fee
            );

            // 이미지 추가, 유지, 교체 또는 삭제
            changePostImage(post, processed, removeImage);

        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, e.getMessage()
            );
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, e.getMessage()
            );
        }
    }

    // 게시글 작성자 권한 검증
    private void validateAuthor(Post post, Long memberId) {
        if (!post.getMember().getId().equals(memberId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "게시글 작성자만 해당 기능을 이용할 수 있습니다.");
        }

        validateActiveMember(post.getMember());
    }

    // 활성 회원 여부 검증
    private void validateActiveMember(Member member) {
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "활성 회원만 해당 기능을 이용할 수 있습니다.");
        }
    }

    // 게시글 모집 마감 메서드
    @Transactional
    public void closePost(Long postId, Long memberId) {

        // 1. 기존 게시글 조회
        Post post = findPostForUpdate(postId);

        // 2. 작성자 권한 확인
        validateAuthor(post, memberId);

        // 3. 모집 마감 처리
        try {
            post.closePost();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    e.getMessage()
            );
        }
    }

    @Transactional
    public void reopenPost(Long postId, Long memberId) {

        // 1. 게시글 조회 및 잠금
        Post post = findPostForUpdate(postId);

        // 2. 작성자 권한 확인
        validateAuthor(post, memberId);

        // 채팅방이 생성된 모임은 모집 재개 불가
        if (chatRoomRepository.existsByPost_Id(postId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "채팅방이 생성된 모임은 모집을 재개할 수 없습니다.");
        }

        int maleCount = countAccepted(post, "MALE");
        int femaleCount = countAccepted(post, "FEMALE");
        if (post.getMatchType() == MatchType.BLIND_DATE
                && maleCount == femaleCount && maleCount == 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "매칭이 확정된 소개팅은 다시 모집할 수 없습니다.");
        }

        // 3. 모집 재개 처리
        try {
            post.reopenPost();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, e.getMessage()
            );
        }
    }

    // 게시글 모집 취소 메서드
    @Transactional
    public void cancelPost(Long postId, Long memberId) {

        // 1. 기존 게시글 조회 및 잠금
        Post post = findPostForUpdate(postId);

        // 2. 작성자 권한 확인
        validateAuthor(post, memberId);

        // 3. 채팅방 생성 여부 확인
        validateChatRoomNotCreated(postId);

        // 이미 진행된 확정 모임인지 확인
        validateMeetingNotHeld(post);

        // 4. 모집 취소
        cancelRecruitment(post);
    }

    // 모집 취소 및 참여자 일괄 거절
    private void cancelRecruitment(Post post) {
        try {
            post.cancelPost();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    e.getMessage()
            );
        }
        participationService.rejectAllByPost(post.getId());
    }

    // 모임 시간이 지났는데 마감하지 않은 게시글 번호 (자동 취소 대상)
    public List<Long> findExpiredPostIds() {
        return postRepository.findExpiredPostIds(PostStatus.RECRUITING, LocalDateTime.now());
    }

    // 모임 시간까지 마감하지 않은 게시글은 성사되지 않은 모임으로 보고 모집을 취소한다
    @Transactional
    public void cancelExpired(Long postId) {

        // 1. 게시글 잠금
        Post post = postRepository.findByIdForUpdate(postId).orElse(null);

        // 2. 잠금을 기다리는 동안 마감, 취소, 삭제되거나 모임 시간이 바뀌었으면 넘어간다
        if (post == null || post.getStatus() != PostStatus.RECRUITING
                || post.getMeetAt().isAfter(LocalDateTime.now())) {
            return;
        }

        // 3. 모집 취소
        cancelRecruitment(post);

        notificationService.notifyPostExpireToHost(post);
    }

    // 확정 참여자가 있는 모임은 모임 시간이 지나면 취소하거나 삭제할 수 없다
    private void validateMeetingNotHeld(Post post) {
        if (isConfirmedMeetingStarted(post)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "모임 시간이 지난 확정 모임은 취소하거나 삭제할 수 없습니다.");
        }
    }

    // 마감됐고, 모임 시간이 지났고, 수락된 참여자가 있는 모임인지 확인
    private boolean isConfirmedMeetingStarted(Post post) {
        return post.getStatus() == PostStatus.CLOSED
                && !post.getMeetAt().isAfter(LocalDateTime.now())
                && participationRepository.existsByPost_IdAndHostFalseAndStatus(
                post.getId(), ParticipationStatus.ACCEPTED);
    }

    private void validateChatRoomNotCreated(Long postId) {

        if (chatRoomRepository.existsByPost_Id(postId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "채팅방이 생성된 모임은 취소하거나 삭제할 수 없습니다.");
        }
    }


    // 게시글 논리 삭제 메서드
    @Transactional
    public void deletePost(Long postId, Long memberId) {

        // 기존 게시글 조회 및 잠금
        Post post = findPostForUpdate(postId);

        // 작성자 권한 확인
        validateAuthor(post, memberId);

        // 채팅방 생성 여부 확인
        validateChatRoomNotCreated(postId);

        // 이미 진행된 확정 모임인지 확인
        validateMeetingNotHeld(post);

        // 아직 모집이 취소되지 않았다면 모집 취소 처리
        if (post.getStatus() != PostStatus.CANCELLED) {
            cancelRecruitment(post);
        }

        softDelete(post);
    }

    @Transactional
    public void deleteAllByMember(Long memberId) {

        List<Post> posts = postRepository.findAllByMemberIdForUpdate(memberId);
        LocalDateTime now = LocalDateTime.now();

        // 진행 예정인 확정 모임 존재 여부 검증
        for (Post post : posts) {
            if (post.getStatus() != PostStatus.CANCELLED
                    && post.getMeetAt().isAfter(now)
                    && chatRoomRepository.existsByPost_Id(post.getId())) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "진행 예정인 확정 모임이 있습니다. 관리자 취소 승인 이후 회원 탈퇴가 가능합니다.");
            }

            // 진행된 모임인데 아직 채팅방이 없으면 참여 결과가 정리될 때까지 탈퇴를 미룬다
            if (!chatRoomRepository.existsByPost_Id(post.getId())
                    && isConfirmedMeetingStarted(post)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "방금 진행된 모임을 정리하고 있습니다. 모집 마감 1시간 후에 다시 시도해 주세요.");
            }
        }

        // 기존 회원 탈퇴 시 게시글 정리 로직
        for (Post post : posts) {
            if (post.getStatus() != PostStatus.CANCELLED
                    && !isMeetingHeld(post, now)) {
                cancelRecruitment(post);
            }
            softDelete(post);
        }
    }

    private boolean isMeetingHeld(Post post, LocalDateTime now) {
        return !post.getMeetAt().isAfter(now) && chatRoomRepository.existsByPost_Id(post.getId());
    }

    private void softDelete(Post post) {

        // 삭제 전 기존 이미지 키 확보
        String oldKey = post.getImageUrl();

        // 게시글 논리 삭제 및 이미지 참조 해제
        post.deletePost();

        // DB 커밋 성공 이후 실제 파일 삭제
        if (oldKey != null) {
            imageCleanup.removeAfterCommit(ImageType.POST, oldKey);
        }

    }

    private String toImageUrl(Long postId, String imageKey) {
        return imageKey == null
                ? null
                : "/api/posts/" + postId + "/image";
    }

    private void changePostImage(Post post, ImageProcessingService.ProcessedImage processed,boolean removeImage) {

        // 이미지 교체와 삭제를 동시에 요청하는 것은 허용하지 않는다.
        if (processed != null && removeImage) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "이미지 첨부와 삭제를 동시에 요청할 수 없습니다.");
        }

        // 이미지 변경 요청이 없으면 기존 이미지를 유지한다.
        if (processed == null && !removeImage) {
            return;
        }

        String oldKey = post.getImageUrl();

        // 기존 이미지 삭제
        if (removeImage) {
            post.changeImage(null);

            if (oldKey != null) {
                imageCleanup.removeAfterCommit(ImageType.POST, oldKey);
            }

            return;
        }

        // 신규 이미지 파일 저장
        String newKey;

        try {
            newKey = imageStorage.save(
                    ImageType.POST,
                    processed.bytes(),
                    processed.extension()
            );
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "게시글 이미지를 저장할 수 없습니다.", e);
        }

        // DB 롤백 시 신규 파일을 삭제하도록 예약
        try {
            imageCleanup.removeOnRollback(ImageType.POST, newKey);
        } catch (RuntimeException e) {
            imageCleanup.removeOrRetry(ImageType.POST, newKey);
            throw e;
        }

        // Entity의 이미지 정보 변경
        post.changeImage(newKey);

        // DB 커밋 성공 이후 기존 이미지 파일 삭제
        if (oldKey != null) {
            imageCleanup.removeAfterCommit(ImageType.POST, oldKey);
        }
    }

    @Transactional
    public PostImageContentDto getPostImage(Long postId, Long memberId) {
        Post post = postRepository.findByIdForShare(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "게시글이 존재하지 않습니다." ));

        // 기존 게시글 상세 조회와 동일한 차단 정책 적용
        blockService.validateContentVisible(
                memberId,
                post.getMember().getId()
        );

        String key = post.getImageUrl();

        if (key == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "등록된 이미지가 없습니다.");
        }

        try {
            return new PostImageContentDto(key, imageStorage.read(ImageType.POST, key),
                    key.endsWith(".png")
                            ? "image/png"
                            : "image/jpeg"
            );
        } catch (NoSuchFileException e) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "이미지 파일을 찾을 수 없습니다.");
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "이미지를 불러올 수 없습니다.", e);
        }
    }


}
