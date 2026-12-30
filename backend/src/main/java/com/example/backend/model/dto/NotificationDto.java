package com.example.backend.model.dto;

import com.example.backend.model.entity.Notification;
import com.example.backend.model.enums.NotificationTargetType;
import com.example.backend.model.enums.NotificationType;

import java.time.LocalDateTime;

public record NotificationDto(Long id,
                              Long receiverId,
                              Long senderId,
                              NotificationType type,
                              NotificationTargetType targetType,
                              Long targetId,
                              String content,
                              LocalDateTime createdAt) {
    public static NotificationDto from(Notification n) {
        return new NotificationDto(n.getId(),
                n.getReceiver().getId(),
                n.getSender() == null ? null : n.getSender().getId(),
                n.getNotificationType(),
                n.getTargetType(),
                n.getTargetId(),
                n.getContent(),
                n.getCreatedAt());
    }
}
