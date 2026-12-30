package com.example.backend.model.repository;

import com.example.backend.model.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @Query("""
            SELECT c FROM ChatMessage c
            JOIN FETCH c.sender
            WHERE c.room.roomId = :roomId AND c.messageId < :before
            ORDER BY c.messageId DESC
            LIMIT :limit
            """)
    List<ChatMessage> findAllByRoomIdAndIdBefore(Long roomId, Long before, Integer limit);

    @Query("""
                SELECT c FROM ChatMessage c
                WHERE c.room.roomId = :roomId
                ORDER BY c.messageId DESC
                LIMIT 1
            """)
    Optional<ChatMessage> findLastByRoomId(Long roomId);

    @Query("""
            SELECT COUNT(c) FROM ChatMessage c
            JOIN ChatRoomMember cm ON cm.room = c.room
            WHERE c.room.roomId = :roomId AND cm.member.id = :memberId
              AND c.messageType <> SYSTEM
              AND c.messageId > COALESCE(cm.lastReadMessageId, 0)
            """)
    int countUnreadMessage(Long roomId, Long memberId);
}
