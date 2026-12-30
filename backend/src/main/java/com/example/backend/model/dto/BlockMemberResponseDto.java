package com.example.backend.model.dto;

import com.example.backend.model.entity.Block;
import com.example.backend.model.enums.BlockType;

import java.time.LocalDateTime;

public record BlockMemberResponseDto(
        Long memberId,
        String nickname,
        BlockType blockType,
        LocalDateTime createdAt
) {

    /** 차단 엔티티를 차단당한 회원 정보로 변환한다. */
    public static BlockMemberResponseDto from(Block block) {
        return new BlockMemberResponseDto(
                block.getBlockedUser().getId(),
                block.getBlockedUser().getNickname(),
                block.getBlockType(),
                block.getCreatedAt()
        );
    }
}
