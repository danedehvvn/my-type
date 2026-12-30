package com.example.backend.service;


import com.example.backend.exception.DuplicateMemberException;
import com.example.backend.model.dto.member.MemberEditDto;
import com.example.backend.model.dto.member.MemberResponseDto;
import com.example.backend.model.entity.Member;
import com.example.backend.model.enums.MemberStatus;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.security.MemberSessionsRevoked;
import com.example.backend.security.TokenManager;
import com.example.backend.security.TokenResult;
import com.example.backend.util.PasswordValidator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(readOnly = true)
public class MemberService {

    private final ParticipationService participationService;
    private final ChatRoomService chatRoomService;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenManager tokenManager;
    private final ProfileImageService profileImageService;
    private final PostService postService;
    private final PostLikeService postLikeService;
    private final PhotoVerificationService photoVerificationService;
    private final ApplicationEventPublisher events;

    public MemberService(ParticipationService participationService,
                         ChatRoomService chatRoomService,
                         MemberRepository memberRepository, PasswordEncoder passwordEncoder, TokenManager tokenManager,
                         ProfileImageService profileImageService, PostService postService,
                         PostLikeService postLikeService,
                         PhotoVerificationService photoVerificationService,
                         ApplicationEventPublisher events) {
        this.participationService = participationService;
        this.chatRoomService = chatRoomService;
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenManager = tokenManager;
        this.profileImageService = profileImageService;
        this.postService = postService;
        this.postLikeService = postLikeService;
        this.photoVerificationService = photoVerificationService;
        this.events = events;
    }

    public MemberResponseDto getMemberById(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));
        if (member.getStatus() != MemberStatus.ACTIVE)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이미 탈퇴한 회원입니다.");
        return MemberResponseDto.from(member);
    }

    @Transactional
    public TokenResult update(MemberEditDto dto, Long memberId) {
        String nickname = null;
        String password = null;
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));

        if (member.getStatus() != MemberStatus.ACTIVE)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이미 탈퇴한 회원입니다.");

        if (!StringUtils.hasText(dto.getCurrentPassword()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "현재 비밀번호를 입력해주세요.");

        if (!passwordEncoder.matches(dto.getCurrentPassword(), member.getPassword()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "입력하신 비밀번호가 일치하지 않습니다.");

        if (StringUtils.hasText(dto.getNickname()) && !dto.getNickname().equals(member.getNickname())) {
            if (memberRepository.existsByNickname(dto.getNickname()))
                throw new DuplicateMemberException("이미 사용하는 닉네임입니다.");
            nickname = dto.getNickname();
        }

        if (dto.getPassword() != null && !dto.getPassword().isEmpty()) {
            PasswordValidator.validate(dto.getPassword());
            if (passwordEncoder.matches(dto.getPassword(), member.getPassword()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "새로운 비밀번호를 입력해주세요.");
            password = passwordEncoder.encode(dto.getPassword());
        }

        member.change(nickname, password);

        if (password != null) {
            tokenManager.revokeIssuedTokens(memberId);
            events.publishEvent(new MemberSessionsRevoked(memberId));
        }

        return tokenManager.issueTokens(member);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(String password, Long memberId, String accessToken) {
        Member member = memberRepository.findWithLockById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "회원이 존재하지 않습니다."));

        if (member.getStatus() != MemberStatus.ACTIVE)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이미 탈퇴한 회원입니다.");

        if (!passwordEncoder.matches(password, member.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "입력하신 비밀번호가 일치하지 않습니다.");
        }

        postService.deleteAllByMember(memberId);
        postLikeService.deleteAllByMember(memberId);
        participationService.cancelAllByMember(memberId);
        chatRoomService.leaveAllByMemberId(memberId);
        photoVerificationService.deleteByMember(memberId);
        profileImageService.deleteAllByMember(memberId);
        member.withdraw();
        tokenManager.blacklistAccessToken(accessToken);
        tokenManager.deleteRefreshToken(memberId);
        tokenManager.blockMember(memberId); // 다른 기기에서 발급받은 토큰까지 차단
    }

}
