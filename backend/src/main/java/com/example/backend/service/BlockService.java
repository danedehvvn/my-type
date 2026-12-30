package com.example.backend.service;

import com.example.backend.model.dto.BlockMemberResponseDto;
import com.example.backend.model.entity.Block;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.BlockType;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.repository.BlockRepository;
import com.example.backend.model.repository.FollowRepository;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.util.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

// 차단 관계에 있는 두 회원의 콘텐츠 접근 및 상호작용을 제한한다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BlockService {

    private static final int MAX_CONTACTS = 2000; // 한번에 받을 수 있는 연락처 수
    private final BlockRepository blockRepository;
    private final MemberRepository memberRepository;
    private final FollowRepository followRepository;

    // 회원을 직접 차단한다.
    @Transactional
    public void block(Long blockerId, Long blockedId) {
        if (blockerId.equals(blockedId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자기 자신은 차단할 수 없습니다.");
        }
        Member blockedUser = memberRepository.findById(blockedId)
                .filter(member -> member.getStatus() != MemberStatus.DELETED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 회원입니다."));
        if (blockRepository.existsByBlocker_IdAndBlockedUser_Id(blockerId, blockedId)) {
            throw alreadyBlocked();
        }
        save(blockerId, blockedUser, BlockType.MANUAL);
    }

    // 신고한 회원을 자동으로 차단한다. 이미 차단한 회원이면 그대로 둔다.
    @Transactional
    public void blockByReport(Long reporterId, Member reportedMember) {
        if (blockRepository.existsByBlocker_IdAndBlockedUser_Id(reporterId, reportedMember.getId())) {
            return;
        }
        save(reporterId, reportedMember, BlockType.REPORT);
    }

    // 차단을 해제한다. 차단할 때 끊긴 팔로우는 복구하지 않는다.
    @Transactional
    public void unblock(Long blockerId, Long blockedId) {
        Block block = blockRepository.findByBlocker_IdAndBlockedUser_Id(blockerId, blockedId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "차단하지 않은 회원입니다."));
        blockRepository.delete(block);
    }

    // 연락처에 있는 번호로 가입한 회원을 모두 차단하고, 새로 차단한 인원을 돌려준다. 번호는 저장하지 않는다.
    @Transactional
    public int blockContacts(Long blockerId, List<String> phones) {
        if (phones == null || phones.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "차단할 연락처를 입력해 주세요.");
        }
        if (phones.size() > MAX_CONTACTS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "연락처는 한 번에 " + MAX_CONTACTS + "개까지 등록할 수 있습니다.");
        }
        Set<String> numbers = phones.stream()
                .filter(Objects::nonNull)
                .map(PhoneNumbers::normalize)
                .collect(Collectors.toSet());

        Set<Long> alreadyBlockedIds = blockRepository.findBlockedIds(blockerId);

        List<Member> contacts = memberRepository.findByPhoneIn(numbers).stream()
                .filter(member -> !member.getId().equals(blockerId)) // 연락처에 내 번호가 있어도 나는 뺀다
                .filter(member -> member.getStatus() != MemberStatus.DELETED)
                .filter(member -> !alreadyBlockedIds.contains(member.getId()))
                .toList();

            contacts.forEach(member -> save(blockerId, member, BlockType.CONTACT));
            return contacts.size();
    }

    // 지인 차단 인원만 알려준다. 누구인지 보여 주면 전화번호로 회원을 알아낼 수 있다.
    public int countContacts(Long blockerId) {
        return blockRepository.countByBlocker_IdAndBlockType(blockerId, BlockType.CONTACT);
    }

    // 지인 차단을 한 번에 해제한다. 직접 차단, 신고로 차단한 회원은 그대로 둔다.
    @Transactional
    public void unblockContacts(Long blockerId) {

        blockRepository.deleteByBlocker_IdAndBlockType(blockerId, BlockType.CONTACT);
    }

    // 내가 차단한 회원 목록을 최신순으로 조회한다.
    public List<BlockMemberResponseDto> findBlocks(Long blockerId) {
        return blockRepository.findAllByBlocker_IdOrderByCreatedAtDescIdDesc(blockerId).stream()
                .filter(block -> block.getBlockType() != BlockType.CONTACT) //지인 차단은 누구인지 드러나지 않게 한다
                .map(BlockMemberResponseDto::from)
                .toList();
    }

    // 양방향 차단 관계에 있는 회원 ID 목록 조회
    public Set<Long> findBlockedIds(Long viewerId) {

        return viewerId == null
                ? Set.of()
                : blockRepository.findRelatedBlockedIds(viewerId);
    }


    // 내가 직접 차단한 회원만 조회한다.
    public Set<Long> findBlockedByMeIds(Long memberId) {
        return memberId == null ? Set.of() : blockRepository.findBlockedIds(memberId);
    }

    // 이 회원을 차단한 회원 번호들을 조회한다.
    public Set<Long> findBlockerIds(Long blockedId) {
        return blockRepository.findBlockerIds(blockedId);
    }

    // 양방향 차단 여부 검증
    public void validateNotBlocked(Long viewerId, Long targetId) {
        if (viewerId == null) {
            return;
        }
        if (blockRepository.existsByBlocker_IdAndBlockedUser_Id(viewerId, targetId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "차단한 회원입니다.");
        }
        // 차단당한 사실이 드러나지 않도록 문구를 다르게 한다
        if (blockRepository.existsByBlocker_IdAndBlockedUser_Id(targetId, viewerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이용할 수 없는 회원입니다.");
        }
    }

    // 차단을 저장하고, 차단한 사람이 상대를 팔로우 중이었다면 끊는다
    private void save(Long blockerId, Member blockedUser, BlockType blockType) {
        try {
            blockRepository.saveAndFlush(Block.builder()
                    .blocker(memberRepository.getReferenceById(blockerId))
                    .blockedUser(blockedUser)
                    .blockType(blockType)
                    .build());
        } catch (DataIntegrityViolationException e) { // 동시 요청으로 UNIQUE 제약에 걸린 경우
            throw alreadyBlocked();
        }
        followRepository.findByFollower_IdAndFollowing_Id(blockerId, blockedUser.getId())
                .ifPresent(followRepository::delete);
    }

    private static ResponseStatusException alreadyBlocked() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "이미 차단한 회원입니다.");
    }

    // 차단 관계에 있는 회원의 콘텐츠 조회 방지
    public void validateContentVisible(Long viewerId, Long targetId) {

        if (viewerId != null
                && blockRepository.existsBetweenMembers(
                viewerId, targetId
        )) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "존재하지 않는 콘텐츠입니다."
            );
        }
    }
}
