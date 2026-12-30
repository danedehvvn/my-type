package com.example.backend.service;

import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.enums.PlanType;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.MemberRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileAccessServiceTest {

    @Mock
    private BlockRepository blockRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private SubscriptionService subscriptionService;

    @InjectMocks
    private ProfileAccessService accessService;

    // 테스트용 정상 회원 설정
    private void mockActiveMember(Long memberId) {

        Member member = mock(Member.class);

        when(member.getStatus())
                .thenReturn(MemberStatus.ACTIVE);

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));
    }

    // 1. 비로그인 회원 접근 제한
    @Test
    void 비로그인_사용자는_프로필을_조회할수없다() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateCanView(null, 2L)
        );

        assertEquals(401, exception.getStatusCode().value());

        verifyNoInteractions(memberRepository, blockRepository);
    }

    // 2. 존재하지 않는 회원 검증
    @Test
    void 존재하지않는_회원은_조회할수없다() {

        when(memberRepository.findById(1L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateActive(1L)
        );

        assertEquals(404, exception.getStatusCode().value());
    }

    // 3. 탈퇴 회원 검증
    @Test
    void 탈퇴한_회원은_정상회원으로_인정하지않는다() {

        Member member = mock(Member.class);

        when(member.getStatus())
                .thenReturn(MemberStatus.DELETED);

        when(memberRepository.findById(1L))
                .thenReturn(Optional.of(member));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateActive(1L)
        );

        assertEquals(404, exception.getStatusCode().value());
    }

    // 4. 본인 프로필 조회
    @Test
    void 본인의_프로필은_조회할수있다() {

        mockActiveMember(1L);

        assertDoesNotThrow(
                () -> accessService.validateCanView(1L, 1L)
        );

        verifyNoInteractions(blockRepository);
    }

    // 5. 차단 관계가 없는 회원 조회
    @Test
    void 차단관계가_없으면_상대방_프로필을_조회할수있다() {

        mockActiveMember(1L);
        mockActiveMember(2L);

        when(blockRepository.existsBetweenMembers(1L, 2L))
                .thenReturn(false);

        assertDoesNotThrow(
                () -> accessService.validateCanView(1L, 2L)
        );
    }

    // 6. 양방향 차단 검증
    @Test
    void 차단관계의_회원은_서로_프로필을_조회할수없다() {

        mockActiveMember(1L);
        mockActiveMember(2L);

        when(blockRepository.existsBetweenMembers(1L, 2L))
                .thenReturn(true);

        when(blockRepository.existsBetweenMembers(2L, 1L))
                .thenReturn(true);

        ResponseStatusException first = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateCanView(1L, 2L)
        );

        ResponseStatusException second = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateCanView(2L, 1L)
        );

        assertEquals(404, first.getStatusCode().value());
        assertEquals(404, second.getStatusCode().value());
    }

    // 7. 존재하지 않는 상대방 프로필 조회 제한
    @Test
    void 조회대상_회원이_존재하지않으면_거부한다() {

        mockActiveMember(1L);

        when(memberRepository.findById(2L))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> accessService.validateCanView(1L, 2L)
        );

        assertEquals(404, exception.getStatusCode().value());

        verifyNoInteractions(blockRepository);
    }

    // 8. 본인 갤러리 조회
    @Test
    void 본인의_갤러리는_구독없이_조회할수있다() {

        assertTrue(
                accessService.canViewGallery(1L, 1L)
        );

        verifyNoInteractions(subscriptionService);
    }

    // 9. 미구독 회원의 갤러리 접근 제한
    @Test
    void 미구독_회원은_타인의_갤러리를_조회할수없다() {

        when(subscriptionService.hasActiveSubscription(
                1L, PlanType.BASIC
        )).thenReturn(false);

        when(subscriptionService.hasActiveSubscription(
                1L, PlanType.HOST
        )).thenReturn(false);

        assertFalse(
                accessService.canViewGallery(1L, 2L)
        );
    }

    // 10. BASIC 구독 회원의 갤러리 조회
    @Test
    void BASIC_구독회원은_갤러리를_조회할수있다() {

        when(subscriptionService.hasActiveSubscription(
                1L, PlanType.BASIC
        )).thenReturn(true);

        assertTrue(
                accessService.canViewGallery(1L, 2L)
        );
    }

    // 11. HOST 구독 회원의 갤러리 조회
    @Test
    void HOST_구독회원은_갤러리를_조회할수있다() {

        when(subscriptionService.hasActiveSubscription(
                1L, PlanType.BASIC
        )).thenReturn(false);

        when(subscriptionService.hasActiveSubscription(
                1L, PlanType.HOST
        )).thenReturn(true);

        assertTrue(
                accessService.canViewGallery(1L, 2L)
        );
    }
}