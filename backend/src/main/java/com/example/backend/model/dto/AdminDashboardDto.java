package com.example.backend.model.dto;

public record AdminDashboardDto(long totalMembers, long todayMembers, long pendingReports, long suspendedMembers,
                                long pendingHosts, long pendingPhotos, long pendingCancellations, long totalPosts) {
}
