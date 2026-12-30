package com.example.backend.model.repository;

import com.example.backend.model.entity.ChatRoomMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    @Query("""
            SELECT c FROM ChatRoomMember c
            JOIN FETCH c.room
            JOIN FETCH c.member
            WHERE c.room.roomId = :roomId
              AND c.member.id = :memberId
              AND c.leftAt IS NULL
            """)
    Optional<ChatRoomMember> findActiveByRoomIdAndMemberId(Long roomId, Long memberId);

    @Query("""
    SELECT c FROM ChatRoomMember c
    JOIN FETCH c.member
    WHERE c.room.roomId = :roomId AND c.leftAt IS NULL
""")
    List<ChatRoomMember> findAllActiveByRoomId(Long roomId);

    @Query("""
    SELECT COUNT(c) FROM ChatRoomMember c
    WHERE c.room.roomId = :roomId AND c.leftAt IS NULL
""")
    int countAllActiveByRoomId(Long roomId);

    @Query("""
                SELECT c FROM ChatRoomMember c
            JOIN FETCH c.member
            WHERE c.member.id = :memberId AND c.leftAt IS NULL
            """)
    List<ChatRoomMember> findAllByRoomMemberId(Long memberId);
}
