package com.example.backend.service;

import com.example.backend.model.enums.ChatRoomType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ParticipationScheduler {

    private final ParticipationService service;
    private final ChatRoomService chatRoomService;
    private final PostService postService;

    @Autowired
    public ParticipationScheduler(ParticipationService service,
                                  ChatRoomService chatRoomService,
                                  PostService postService) {
        this.service = service;
        this.chatRoomService = chatRoomService;
        this.postService = postService;
    }

    // 1분 (60,000ms) 마다 실행
    @Scheduled(fixedDelay = 60000)
    public void rejectExpired() {
        for (Long postId : service.findExpiredPostIds()) {
            try {
                service.rejectExpired(postId);
            } catch (RuntimeException e) {
                // 한 게시글이 실패해도 나머지는 계속 처리한다
                log.error("자동 거절 실패 postId = {}", postId, e);
            }
        }
    }

    // 마감 1시간 뒤 수락 결과가 확정되면 채팅방을 자동으로 만든다
    @Scheduled(fixedDelay = 60000)
    public void createChatRooms() {
        for (Long postId : service.findPostIdsForChatRoom()) {
            try {
                chatRoomService.create(postId);
            } catch (RuntimeException e) {
                // 한 게시글이 실패해도 나머지 채팅방은 계속 만든다
                log.error("채팅방 자동 생성 실패 postId = {}", postId, e);
            }
        }
    }

    // 모임 시간이 지나도록 마감하지 않은 게시글은 자동으로 취소한다
    @Scheduled(fixedDelay = 60000)
    public void cancelExpiredPosts() {
        for (Long postId : postService.findExpiredPostIds()) {
            try {
                postService.cancelExpired(postId);
            } catch (RuntimeException e) {
                // 한 게시글이 실패해도 나머지는 계속 처리한다
                log.error("모집 자동 취소 실패 postId = {}", postId, e);
            }
        }
    }
}
