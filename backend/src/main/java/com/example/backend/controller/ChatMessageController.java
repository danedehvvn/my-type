package com.example.backend.controller;

import com.example.backend.model.dto.chat.ChatMessageRequestDto;
import com.example.backend.model.dto.chat.ChatMessageResponseDto;
import com.example.backend.security.ApiResponse;
import com.example.backend.service.ChatRoomService;
import org.springframework.messaging.handler.annotation.*;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

@Controller
public class ChatMessageController {
    private final ChatRoomService chatRoomService;

    public ChatMessageController(ChatRoomService chatRoomService) {
        this.chatRoomService = chatRoomService;
    }

    @MessageMapping("/{roomId}")
    @SendTo("/topic/{roomId}")
    public ChatMessageResponseDto send(@DestinationVariable Long roomId,
                                       ChatMessageRequestDto request,
                                       Principal principal) {
        return chatRoomService.send(roomId, Long.valueOf(principal.getName()), request.content());
    }

    // 에러 발생 시 queue로 전달
    @MessageExceptionHandler(ResponseStatusException.class)
    @SendToUser(destinations = "/queue/error", broadcast = false)
    public ApiResponse<Void> handleError(ResponseStatusException e) {
        return ApiResponse.fail(e.getReason());
    }
}
/*
1. 연결 검사

CONNECT
accept-version:1.2
host:localhost



2. 채팅방 구독 처리

SUBSCRIBE
id:sub-0 <- 이건 필수 부분인데 js가 알아서 맞춰주는 방식
destination:/topic/{roomId}

[널 문자 대입]

3. 메시지 전달

SEND
destination:/app/{roomId}
content-type:application/json

{"content":"메시지 전송"}[널 문자 대입]
*/
