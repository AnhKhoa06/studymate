package com.studymate.insight.dto;

public record DashboardSummaryDto(
        int days,
        long totalRooms,
        long totalAvailableRooms,
        long totalBookings,
        long pendingBookings,
        long approvedBookings,
        long completedBookings,
        long rejectedBookings,
        long cancelledBookings,
        long noShowBookings,
        double occupancyRatePercent
) {
}
