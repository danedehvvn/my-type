package com.example.backend.service;

import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.ImageType;
import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;
import com.example.backend.model.repository.ChatRoomRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.ParticipationRepository;
import com.example.backend.model.repository.PostRepository;
import com.example.backend.model.dto.post.PostUpdateRequestDto;
import com.example.backend.model.enums.ParticipationStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    private static final Long POST_ID = 1L;
    private static final Long HOST_ID = 1L;

    @Mock
    private PostRepository postRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private PostLikeService postLikeService;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ParticipationService participationService;

    @Mock
    private BlockService blockService;

    @Mock
    private ImageProcessingService imageProcessor;

    @Mock
    private LocalImageStorageService imageStorage;

    @Mock
    private ImageCleanupService imageCleanup;

    @Mock
    private ChatRoomRepository chatRoomRepository;

    @InjectMocks
    private PostService postService;

    private Post post;

    @BeforeEach
    void setUp() {
        Member host = Member.create(
                "host@test.com",
                "pw",
                "테스트",
                "테스트",
                "MALE",
                LocalDate.of(1999, 1, 1),
                "01012345678"
        );

        ReflectionTestUtils.setField(host, "id", HOST_ID);

        post = new Post(
                host,
                MatchType.MEETING,
                "테스트 미팅",
                "내용",
                null,
                "서울",
                null,
                LocalDateTime.now().plusDays(1),
                (byte) 3,
                (byte) 3,
                0
        );

        ReflectionTestUtils.setField(post, "id", POST_ID);

        post.changeImage("test.png");
        post.closePost();

        lenient().when(postRepository.findByIdForUpdate(POST_ID))
                .thenReturn(Optional.of(post));
    }

    @Test
    void 채팅방이_생성된_게시글은_모집_취소할_수_없다() {

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> postService.cancelPost(POST_ID, HOST_ID)
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(PostStatus.CLOSED, post.getStatus());

        verifyNoInteractions(participationService);
    }

    @Test
    void 채팅방이_생성된_게시글은_삭제할_수_없다() {

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> postService.deletePost(POST_ID, HOST_ID)
        );

        assertEquals(409, exception.getStatusCode().value());
        assertNull(post.getDeletedAt());
        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertEquals("test.png", post.getImageUrl());

        verifyNoInteractions(participationService, imageCleanup);
    }

    @Test
    void 채팅방이_없으면_모집을_취소할_수_있다() {

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(false);

        postService.cancelPost(POST_ID, HOST_ID);

        assertEquals(PostStatus.CANCELLED, post.getStatus());

        verify(participationService).rejectAllByPost(POST_ID);
    }

    @Test
    void 채팅방이_없으면_게시글을_삭제할_수_있다() {

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(false);

        postService.deletePost(POST_ID, HOST_ID);

        assertEquals(PostStatus.CANCELLED, post.getStatus());
        assertNotNull(post.getDeletedAt());
        assertNull(post.getImageUrl());

        verify(participationService).rejectAllByPost(POST_ID);

        verify(imageCleanup)
                .removeAfterCommit(ImageType.POST, "test.png");
    }

    @Test
    void 참여_신청_이력이_있으면_참가비를_변경할_수_없다() {
        post.reopenPost();

        when(participationRepository.existsByPost_IdAndHostFalse(POST_ID))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> postService.updatePost(
                        POST_ID, HOST_ID, createUpdateRequest(5000),
                        null, false
                )
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(0, post.getFee());
    }

    @Test
    void 참여_신청_이력이_없으면_참가비를_변경할_수_있다() {
        post.reopenPost();

        when(participationRepository.existsByPost_IdAndHostFalse(POST_ID))
                .thenReturn(false);

        postService.updatePost(
                POST_ID, HOST_ID, createUpdateRequest(5000),
                null, false
        );

        assertEquals(5000, post.getFee());
    }

    @Test
    void 참가비를_변경하지_않으면_게시글을_수정할_수_있다() {
        post.reopenPost();

        postService.updatePost(
                POST_ID, HOST_ID, createUpdateRequest(0),
                null, false
        );

        assertEquals(0, post.getFee());
        assertEquals("수정된 제목", post.getTitle());

        verify(participationRepository, never())
                .existsByPost_IdAndHostFalse(POST_ID);
    }

    private PostUpdateRequestDto createUpdateRequest(int fee) {
        return new PostUpdateRequestDto(
                "수정된 제목",
                post.getContent(),
                post.getMeetingPurpose(),
                post.getRegion(),
                post.getPlace(),
                post.getMeetAt(),
                (int) post.getMaleCapacity(),
                (int) post.getFemaleCapacity(),
                fee
        );
    }

    @Test
    void 진행_예정인_확정_모임이_있으면_탈퇴용_게시글_삭제를_거절한다() {

        when(postRepository.findAllByMemberIdForUpdate(HOST_ID))
                .thenReturn(List.of(post));

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> postService.deleteAllByMember(HOST_ID)
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertNull(post.getDeletedAt());

        verifyNoInteractions(participationService, imageCleanup);
    }

    @Test
    void 이미_취소된_모임은_탈퇴용_게시글_삭제가_가능하다() {

        post.cancelPost();

        when(postRepository.findAllByMemberIdForUpdate(HOST_ID))
                .thenReturn(List.of(post));

        postService.deleteAllByMember(HOST_ID);

        assertEquals(PostStatus.CANCELLED, post.getStatus());
        assertNotNull(post.getDeletedAt());
        assertNull(post.getImageUrl());

        verifyNoInteractions(participationService);
    }

    @Test
    void 채팅방이_생성되지_않은_모임은_탈퇴용_게시글_삭제가_가능하다() {

        when(postRepository.findAllByMemberIdForUpdate(HOST_ID))
                .thenReturn(List.of(post));

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(false);

        postService.deleteAllByMember(HOST_ID);

        assertEquals(PostStatus.CANCELLED, post.getStatus());
        assertNotNull(post.getDeletedAt());

        verify(participationService).rejectAllByPost(POST_ID);


    }

    @Test
    void 모임_시간이_지난_확정_모임은_취소하지_않고_논리_삭제한다() {

        ReflectionTestUtils.setField(
                post, "meetAt", LocalDateTime.now().minusDays(1)
        );

        when(postRepository.findAllByMemberIdForUpdate(HOST_ID))
                .thenReturn(List.of(post));

        when(chatRoomRepository.existsByPost_Id(POST_ID))
                .thenReturn(true);

        postService.deleteAllByMember(HOST_ID);

        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertNotNull(post.getDeletedAt());

        verifyNoInteractions(participationService);
    }

    @Test
    void 모임_시간이_지난_확정_모임은_취소할_수_없다() {
        ReflectionTestUtils.setField(post, "meetAt", LocalDateTime.now().minusMinutes(10));
        when(participationRepository.existsByPost_IdAndHostFalseAndStatus(
                POST_ID, ParticipationStatus.ACCEPTED)).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> postService.cancelPost(POST_ID, HOST_ID));

        assertEquals(409, e.getStatusCode().value());
        assertEquals(PostStatus.CLOSED, post.getStatus());
        verifyNoInteractions(participationService);
    }

    @Test
    void 진행된_모임이_정리되기_전에는_탈퇴할_수_없다() {
        ReflectionTestUtils.setField(post, "meetAt", LocalDateTime.now().minusMinutes(10));
        when(participationRepository.existsByPost_IdAndHostFalseAndStatus(
                POST_ID, ParticipationStatus.ACCEPTED)).thenReturn(true);
        when(postRepository.findAllByMemberIdForUpdate(HOST_ID)).thenReturn(List.of(post));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> postService.deleteAllByMember(HOST_ID));

        assertEquals(409, e.getStatusCode().value());
        assertNull(post.getDeletedAt());
        verifyNoInteractions(participationService);
    }

    @Test
    void 모임_시간이_지난_글은_마감할_수_없다() {
        ReflectionTestUtils.setField(post, "status", PostStatus.RECRUITING);
        ReflectionTestUtils.setField(post, "meetAt", LocalDateTime.now().minusMinutes(1));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> postService.closePost(POST_ID, HOST_ID));

        assertEquals(409, e.getStatusCode().value());
        assertEquals(PostStatus.RECRUITING, post.getStatus());
    }
}