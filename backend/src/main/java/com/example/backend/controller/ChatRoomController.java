package com.example.backend.controller;

import com.example.backend.model.dto.chat.ChatMessageResponseDto;
import com.example.backend.model.dto.chat.ChatRoomDto;
import com.example.backend.model.enums.ChatRoomType;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.ChatRoomService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("api/chatroom")
public class ChatRoomController {
    private final ChatRoomService chatRoomService;

    @Autowired
    public ChatRoomController(ChatRoomService chatRoomService) {
        this.chatRoomService = chatRoomService;
    }

// 허용되지 않은 접근 제한 위해 제거
//    @PostMapping("/posts/{postId}")
//    public ResponseEntity<ApiResponse<ChatRoomDto>> createChatRoom(@PathVariable Long postId) {
//        return ResponseEntity.status(HttpStatus.CREATED)
//                .body(ApiResponse.success("채팅방 생성 성공",
//                        chatRoomService.create(postId, ChatRoomType.GROUP)));
//    }

    @DeleteMapping("/{roomId}/me")
    public ResponseEntity<ApiResponse<Void>> leave(@PathVariable Long roomId,
                                      @AuthenticationPrincipal Long memberId) {
        chatRoomService.leave(roomId, memberId);
        return ResponseEntity.ok(ApiResponse.success("채팅방 나가기 성공", null));
    }

    @GetMapping("/{roomId}")
    public ResponseEntity<ApiResponse<ChatRoomDto>> findChatRoomDto(@PathVariable Long roomId,
                                                                    @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("채팅방 조회 성공",
                chatRoomService.findById(roomId, memberId)));
    }

    @GetMapping("/{roomId}/messages")
    public ResponseEntity<ApiResponse<List<ChatMessageResponseDto>>> getMessages(@PathVariable Long roomId,
                                                                                 @RequestParam Long before,
                                                                                 @AuthenticationPrincipal Long memberId) {
        return ResponseEntity.ok(ApiResponse.success("이전 메시지 조회 성공",
                chatRoomService.getMessages(roomId, memberId, before)));
    }

    @PatchMapping("/{roomId}/read")
    public ResponseEntity<ApiResponse<Void>> markAsRead(@PathVariable Long roomId,
                                                        @AuthenticationPrincipal Long memberId) {
        chatRoomService.markAsRead(roomId, memberId);
        return ResponseEntity.ok(ApiResponse.success("읽음 처리 성공", null));
    }
}
