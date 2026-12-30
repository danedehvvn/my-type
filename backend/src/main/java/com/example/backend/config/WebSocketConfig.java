package com.example.backend.config;

import com.example.backend.model.repository.ChatRoomMemberRepository;
import org.jspecify.annotations.Nullable;
import com.example.backend.security.MemberSessionsRevoked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import java.io.IOException;
import java.security.Principal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final Pattern ROOM_TOPIC = Pattern.compile("/topic/(\\d{1,18})(/read)?");

    private static final Logger log = LoggerFactory.getLogger(WebSocketConfig.class);
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final ChatRoomMemberRepository chatRoomMemberRepository;

    @Autowired
    public WebSocketConfig(ChatRoomMemberRepository chatRoomMemberRepository) {
        this.chatRoomMemberRepository = chatRoomMemberRepository;
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                super.afterConnectionEstablished(session);
                sessions.put(session.getId(), session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                sessions.remove(session.getId());
                super.afterConnectionClosed(session, status);
            }
        });
    }

    // 정지 또는 비밀번호 변경이 커밋된 뒤 기존 기기들의 채팅 구독도 종료한다.
    @TransactionalEventListener
    public void disconnectRevokedMember(MemberSessionsRevoked event) {
        String memberId = event.memberId().toString();
        for (WebSocketSession session : sessions.values()) {
            if (session.getPrincipal() == null || !memberId.equals(session.getPrincipal().getName())) continue;
            try {
                session.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException e) {
                log.warn("회원의 채팅 연결을 종료하지 못했습니다. sessionId={}", session.getId(), e);
            }
        }
    }

    // 서버로 들어오는 소켓 메시지 검사
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public @Nullable Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
                String destination = accessor.getDestination();
                boolean allowed = switch (accessor.getCommand()) {
                    case SUBSCRIBE -> canSubscribe(accessor.getUser(), destination);
                    case SEND -> destination != null && destination.startsWith("/app/");
                    case null, default -> true;
                };
                return allowed ? message : null;
            }
        });
    }

    private boolean canSubscribe(Principal user, String destination) {
        if(user == null || destination == null) return false;
        if(destination.equals("/user/queue/error")) return true; // 전송 실패 메시지는 항상 true

        Matcher matcher = ROOM_TOPIC.matcher(destination);
        return matcher.matches() &&
                chatRoomMemberRepository.findActiveByRoomIdAndMemberId(
                        Long.valueOf(matcher.group(1)),
                        Long.valueOf(user.getName())).isPresent();
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/chat").withSockJS();
        registry.setPreserveReceiveOrder(true); // 보내는 순서 유지
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // "/app"으로 시작하는 메시지가 message-handling methods로 라우팅 되도록 정의
        registry.setApplicationDestinationPrefixes("/app");
        // "/topic"으로 시작하는 메시지가 메시지 브로커로 라오팅 되어야 한다고 정의
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setPreservePublishOrder(true); // 받는 순서 유지
    }
}
