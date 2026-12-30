package com.example.backend.model.repository;

import com.example.backend.model.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    // 게시글에 연결된 채팅방이 존재하는지 확인
    boolean existsByPost_Id(Long postId);

    // 게시글에 연결된 채팅방 조회
    Optional<ChatRoom> findByPost_Id(Long postId);

    @Query("""
            SELECT c FROM ChatRoom c
            JOIN ChatRoomMember cm
                ON c.roomId = cm.room.roomId
                    AND cm.member.id = :memberId
                    AND cm.leftAt IS NULL
            """)
    List<ChatRoom> findAllByMemberId(Long memberId);

    // 두 아이디가 모두 들어있는 1:1 대화방 1개 탐색
    @Query("""
            SELECT c FROM ChatRoom c
            JOIN ChatRoomMember cm1 ON cm1.room = c AND cm1.member.id = :id1 AND cm1.leftAt IS NULL
            JOIN ChatRoomMember cm2 ON cm2.room = c AND cm2.member.id = :id2 AND cm2.leftAt IS NULL
            WHERE c.roomType = DIRECT
            ORDER BY c.roomId DESC
            LIMIT 1
            """)
    Optional<ChatRoom> findDirectByBothId(Long id1, Long id2);
}
