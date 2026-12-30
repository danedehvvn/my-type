package com.example.backend.service;

import com.example.backend.model.dto.CommentDto;
import com.example.backend.model.entity.Comment;
import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Post;
import com.example.backend.model.enums.MatchType;
import com.example.backend.model.repository.CommentRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.PostRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    private static final Long POST_ID = 10L;
    private static final Long A = 1L;
    private static final Long B = 2L;

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BlockService blockService;
    @InjectMocks
    private CommentService commentService;

    private static Member member(Long id) {
        Member member = Member.create(id + "@test.com", "pw", "회원" + id, "회원" + id, "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-000" + id);
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static Comment comment(Long id, Member writer, Comment parent) {
        return Comment.builder().id(id).member(writer).parent(parent).content("댓글" + id).build();
    }

    private static List<Long> ids(List<CommentDto> comments) {
        return comments.stream().map(CommentDto::id).toList();
    }

    // A 의 댓글(1)에 B 의 답글(3)과 A 의 답글(4), B 의 댓글(2)에 A 의 답글(5)
    @BeforeEach
    void setUp() {
        Member a = member(A);
        Member b = member(B);
        Post post = new Post(a, MatchType.MEETING, "3:3 미팅", "내용", null, "서울", null,
                LocalDateTime.now().plusDays(1), (byte) 3, (byte) 3, 0);
        Comment first = comment(1L, a, null);
        Comment second = comment(2L, b, null);
        when(postRepository.findById(POST_ID)).thenReturn(Optional.of(post));
        when(commentRepository.findByPostIdOrderByCreatedAtDescIdDesc(POST_ID)).thenReturn(List.of(
                comment(5L, a, second), comment(4L, a, first), comment(3L, b, first), second, first));
    }

    @Test
    void 차단한_회원의_댓글과_그_아래_답글은_보이지_않는다() {
        when(blockService.findBlockedIds(A)).thenReturn(Set.of(B));

        List<CommentDto> result = commentService.findAll(POST_ID, A);

        assertEquals(List.of(1L), ids(result));
        assertEquals(List.of(4L), ids(result.getFirst().children()));
    }

    @Test
    void 차단하지_않은_회원에게는_모든_댓글이_보인다() {
        when(blockService.findBlockedIds(B)).thenReturn(Set.of());

        List<CommentDto> result = commentService.findAll(POST_ID, B);

        assertEquals(List.of(2L, 1L), ids(result));
        assertEquals(List.of(5L), ids(result.get(0).children()));
        assertEquals(List.of(4L, 3L), ids(result.get(1).children()));
    }
}
