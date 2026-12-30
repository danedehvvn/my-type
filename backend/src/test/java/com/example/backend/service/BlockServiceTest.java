package com.example.backend.service;

import com.example.backend.model.entity.Block;
import com.example.backend.model.entity.Follow;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.BlockType;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.FollowRepository;
import com.example.backend.model.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BlockServiceTest {

    private static final Long A = 1L;
    private static final Long B = 2L;

    @Mock
    private BlockRepository blockRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private FollowRepository followRepository;
    @InjectMocks
    private BlockService blockService;

    private static Member member(Long id) {
        Member member = Member.create(id + "@test.com", "pw", "회원" + id, "회원" + id, "FEMALE",
                LocalDate.of(1999, 1, 1), "010-0000-000" + id);
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private static void assertStatus(HttpStatus expected, Runnable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }

    private Block savedBlock() {
        ArgumentCaptor<Block> captor = ArgumentCaptor.forClass(Block.class);
        verify(blockRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    @Test
    void 차단하면_저장하고_내가_한_팔로우만_끊는다() {
        Member a = member(A);
        Member b = member(B);
        Follow follow = new Follow(a, b);
        when(memberRepository.findById(B)).thenReturn(Optional.of(b));
        when(memberRepository.getReferenceById(A)).thenReturn(a);
        when(followRepository.findByFollower_IdAndFollowing_Id(A, B)).thenReturn(Optional.of(follow));

        blockService.block(A, B);

        Block saved = savedBlock();
        assertSame(a, saved.getBlocker());
        assertSame(b, saved.getBlockedUser());
        assertEquals(BlockType.MANUAL, saved.getBlockType());
        verify(followRepository).delete(follow);
        verify(followRepository, never()).findByFollower_IdAndFollowing_Id(B, A);
    }

    @Test
    void 자기_자신은_차단할_수_없다() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> blockService.block(A, A));
        verifyNoInteractions(blockRepository);
    }

    @Test
    void 없거나_탈퇴한_회원은_차단할_수_없다() {
        Member withdrawn = member(B);
        withdrawn.withdraw();
        when(memberRepository.findById(B)).thenReturn(Optional.empty(), Optional.of(withdrawn));

        assertStatus(HttpStatus.NOT_FOUND, () -> blockService.block(A, B));
        assertStatus(HttpStatus.NOT_FOUND, () -> blockService.block(A, B));
    }

    @Test
    void 이미_차단한_회원은_다시_차단할_수_없다() {
        when(memberRepository.findById(B)).thenReturn(Optional.of(member(B)));
        when(blockRepository.existsByBlocker_IdAndBlockedUser_Id(A, B)).thenReturn(true);

        assertStatus(HttpStatus.CONFLICT, () -> blockService.block(A, B));
        verify(blockRepository, never()).saveAndFlush(any());
    }

    @Test
    void 동시에_차단해_UNIQUE_제약에_걸리면_409() {
        when(memberRepository.findById(B)).thenReturn(Optional.of(member(B)));
        when(blockRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk"));

        assertStatus(HttpStatus.CONFLICT, () -> blockService.block(A, B));
    }

    @Test
    void 신고하면_REPORT_유형으로_차단한다() {
        blockService.blockByReport(A, member(B));

        assertEquals(BlockType.REPORT, savedBlock().getBlockType());
    }

    @Test
    void 이미_차단한_회원을_신고해도_오류_없이_넘어간다() {
        when(blockRepository.existsByBlocker_IdAndBlockedUser_Id(A, B)).thenReturn(true);

        blockService.blockByReport(A, member(B));

        verify(blockRepository, never()).saveAndFlush(any());
    }

    @Test
    void 차단을_해제한다() {
        Block block = Block.builder().blocker(member(A)).blockedUser(member(B)).build();
        when(blockRepository.findByBlocker_IdAndBlockedUser_Id(A, B)).thenReturn(Optional.of(block), Optional.empty());

        blockService.unblock(A, B);
        verify(blockRepository).delete(block);
        assertStatus(HttpStatus.NOT_FOUND, () -> blockService.unblock(A, B));
    }

    @Test
    void 상대만_나를_차단한_경우_내가_차단한_목록에서는_제외된다() {
        when(blockRepository.findRelatedBlockedIds(A)).thenReturn(Set.of(B));
        when(blockRepository.findBlockedIds(A)).thenReturn(Set.of());

        assertEquals(Set.of(B), blockService.findBlockedIds(A));
        assertEquals(Set.of(), blockService.findBlockedByMeIds(A));
    }

    @Test
    void 차단은_양방향이고_비로그인은_통과한다() {
        when(blockRepository.existsBetweenMembers(A, B))
                .thenReturn(true);
        when(blockRepository.existsBetweenMembers(B, A))
                .thenReturn(true);
        when(blockRepository.existsByBlocker_IdAndBlockedUser_Id(A, B)).thenReturn(true);
        when(blockRepository.existsByBlocker_IdAndBlockedUser_Id(B, A)).thenReturn(false);

        assertStatus(HttpStatus.FORBIDDEN, () -> blockService.validateNotBlocked(A, B));

        assertStatus(HttpStatus.FORBIDDEN, () -> blockService.validateNotBlocked(B, A));

        assertStatus(HttpStatus.NOT_FOUND, () -> blockService.validateContentVisible(A, B));

        assertStatus(HttpStatus.NOT_FOUND, () -> blockService.validateContentVisible(B, A));

        assertDoesNotThrow(() -> blockService.validateNotBlocked(null, B));

        assertEquals(Set.of(), blockService.findBlockedIds(null));
        assertEquals(Set.of(), blockService.findBlockedByMeIds(null));
    }
}
