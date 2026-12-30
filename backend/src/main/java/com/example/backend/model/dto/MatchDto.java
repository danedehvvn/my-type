package com.example.backend.model.dto;

import com.example.backend.model.entity.Member;
import com.example.backend.model.entity.Notification;

// 매칭 상대와 지금 상태
public record MatchDto(Long memberId,
                       String nickname,
                       Status status) {

    public enum Status {
        NONE,       // 요청 없음
        SENT,       // 내가 요청함
        RECEIVED,   // 상대가 요청함
        MATCHED,    // 성사
        REJECTED    // 내가 거절함
    }

    public static MatchDto sent(Member partner) {
        return new MatchDto(partner.getId(), partner.getNickname(), Status.SENT);
    }

    public static MatchDto matched(Member partner) {
        return new MatchDto(partner.getId(), partner.getNickname(), Status.MATCHED);
    }

    public static MatchDto reject(Member other) {
        return new MatchDto(other.getId(), other.getNickname(), Status.REJECTED);
    }

    // match: 두 사람 사이의 가장 최근 매칭 요청 (없으면 null)
    public static MatchDto of(Member partner, Notification match) {
        return new MatchDto(partner.getId(), partner.getNickname(), statusOf(partner, match));
    }

    private static Status statusOf(Member partner, Notification match) {
        if (match == null) return Status.NONE;
        boolean received = match.getSender().getId().equals(partner.getId());
        return switch (match.getNotificationType()) {
            case MATCH_REQUEST -> received ? Status.RECEIVED : Status.SENT;
            case MATCH_ACCEPTED -> Status.MATCHED;
            case MATCH_REJECTED -> received ? Status.REJECTED : Status.SENT;
            default -> throw new IllegalArgumentException("매칭 알림이 아닙니다: " + match.getNotificationType());
        };
    }
}
