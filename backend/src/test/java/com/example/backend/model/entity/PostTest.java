package com.example.backend.model.entity;

import com.example.backend.model.enums.MatchType;
import com.example.backend.model.enums.PostStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PostTest {

    private Post newPost() {
        Member host = Member.create("host@test.com", "pw", "민지", "민지", "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-0000");
        return new Post(host, MatchType.MEETING, "3:3 미팅", "내용", null, "서울", null,
                LocalDateTime.now().plusDays(1), (byte) 3, (byte) 3, 0);
    }

    @Test
    void 모집중인_글은_마감할_수_있다() {
        Post post = newPost();
        post.closePost();
        assertEquals(PostStatus.CLOSED, post.getStatus());
    }

    @Test
    void 이미_마감된_글은_다시_마감할_수_없다() {
        Post post = newPost();
        post.closePost();
        assertThrows(IllegalStateException.class, post::closePost);
    }

    @Test
    void 과거_모임_일시로_게시글을_생성할_수_없다() {
        Post post = newPost();

        assertThrows(IllegalArgumentException.class, () ->
                new Post(
                        post.getMember(),
                        MatchType.MEETING,
                        "테스트",
                        "내용",
                        null,
                        "서울",
                        null,
                        LocalDateTime.now().minusDays(1),
                        (byte) 3,
                        (byte) 3,
                        0
                )
        );
    }
    @Test
    void 과거_모임_일시로_게시글을_수정할_수_없다() {
        Post post = newPost();

        assertThrows(IllegalArgumentException.class, () ->
                post.updatePost(
                        "수정 제목",
                        "내용",
                        null,
                        "서울",
                        null,
                        LocalDateTime.now().minusDays(1),
                        (byte) 3,
                        (byte) 3,
                        0
                )
        );
    }

    @Test
    void 모임_시간이_지난_게시글은_모집을_재개할_수_없다() {
        Post post = newPost();
        post.closePost();

        ReflectionTestUtils.setField(
                post,
                "meetAt",
                LocalDateTime.now().minusMinutes(1)
        );

        assertThrows(
                IllegalStateException.class,
                post::reopenPost
        );

        assertEquals(PostStatus.CLOSED, post.getStatus());
    }

    private Post createValidationPost(String content, int male, int female) {
        Post post = newPost();

        return new Post(
                post.getMember(),
                MatchType.MEETING,
                "검증 테스트",
                content,
                null,
                "서울",
                null,
                LocalDateTime.now().plusDays(1),
                (byte) male,
                (byte) female,
                0
        );
    }

    @Test
    void 게시글_내용_2000자는_등록할_수_있다() {
        Post post = createValidationPost("가".repeat(2000), 3, 3);

        assertEquals(2000, post.getContent().length());
    }

    @Test
    void 게시글_내용_2001자는_등록할_수_없다() {
        assertThrows(IllegalArgumentException.class,
                () -> createValidationPost("가".repeat(2001), 3, 3));
    }

    @Test
    void 모집_정원은_성별별_1명부터_10명까지_허용한다() {
        Post post = createValidationPost("내용", 1, 10);

        assertEquals(1, post.getMaleCapacity());
        assertEquals(10, post.getFemaleCapacity());
    }

    @Test
    void 모집_정원이_0명이거나_11명이면_거부한다() {
        assertThrows(IllegalArgumentException.class,
                () -> createValidationPost("내용", 0, 3));

        assertThrows(IllegalArgumentException.class,
                () -> createValidationPost("내용", 3, 11));
    }

    @Test
    void 게시글_상태가_변경되면_수정_일시를_갱신한다() {
        Post post = newPost();
        LocalDateTime oldTime = LocalDateTime.now().minusDays(1);

        // 모집 마감
        post.closePost();
        assertEquals(post.getClosedAt(), post.getUpdatedAt());

        // 모집 재개
        ReflectionTestUtils.setField(post, "updatedAt", oldTime);
        post.reopenPost();
        assertTrue(post.getUpdatedAt().isAfter(oldTime));

        // 모집 취소
        ReflectionTestUtils.setField(post, "updatedAt", oldTime);
        post.cancelPost();
        assertTrue(post.getUpdatedAt().isAfter(oldTime));

        // 논리 삭제
        post.deletePost();
        assertEquals(post.getDeletedAt(), post.getUpdatedAt());
    }

}
