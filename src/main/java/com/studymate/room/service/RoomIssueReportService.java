package com.studymate.room.service;

import com.studymate.room.dto.RoomIssueReportDto;
import com.studymate.room.dto.RoomIssueReportRequest;
import com.studymate.room.entity.Booking;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.IssueStatus;
import com.studymate.room.entity.RoomIssueReport;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.RoomIssueReportRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class RoomIssueReportService {

    private final RoomIssueReportRepository reportRepository;
    private final BookingRepository bookingRepository;
    private final GroupLeaderChecker groupLeaderChecker;
    private final GroupMembershipChecker groupMembershipChecker;

    public RoomIssueReportService(RoomIssueReportRepository reportRepository,
                                  BookingRepository bookingRepository,
                                  GroupLeaderChecker groupLeaderChecker,
                                  GroupMembershipChecker groupMembershipChecker) {
        this.reportRepository = reportRepository;
        this.bookingRepository = bookingRepository;
        this.groupLeaderChecker = groupLeaderChecker;
        this.groupMembershipChecker = groupMembershipChecker;
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public RoomIssueReportDto createReport(Long bookingId, Long currentUserId, RoomIssueReportRequest request) {
        if (currentUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        Booking booking = bookingRepository.findByIdWithRoom(bookingId)
                .orElseThrow(() -> new BookingService.BookingNotFoundException("Không tìm thấy đơn đặt phòng"));

        boolean canAccess = Objects.equals(booking.getRequestedByUserId(), currentUserId)
                || groupLeaderChecker.isGroupLeader(currentUserId, booking.getGroupId())
                || groupMembershipChecker.isGroupMember(currentUserId, booking.getGroupId());
        if (!canAccess) {
            throw new AccessDeniedException("Bạn không có quyền báo cáo sự cố cho đơn đặt phòng của nhóm khác");
        }

        if (booking.getStatus() != BookingStatus.CHECKED_IN && booking.getStatus() != BookingStatus.COMPLETED) {
            throw new IllegalStateException("Chỉ có thể báo cáo sự cố sau khi đã check-in hoặc trả phòng");
        }

        RoomIssueReport report = new RoomIssueReport();
        report.setRoom(booking.getRoom());
        report.setBookingId(booking.getId());
        report.setReportedByUserId(currentUserId);
        report.setCategory(request.getCategory());
        report.setDescription(request.getDescription().trim());
        report.setStatus(IssueStatus.OPEN);
        report.setCreatedAt(LocalDateTime.now());

        RoomIssueReport saved = reportRepository.save(report);
        return reportRepository.findDtoById(saved.getId())
                .orElseThrow(() -> new IllegalStateException("Không tải lại được báo cáo sự cố"));
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public Page<RoomIssueReportDto> listReports(IssueStatus status, Long roomId, Pageable pageable) {
        return reportRepository.searchIssues(status, roomId, pageable);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public long countOpenReports() {
        return reportRepository.countByStatus(IssueStatus.OPEN);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public RoomIssueReportDto getReport(Long reportId) {
        return reportRepository.findDtoById(reportId)
                .orElseThrow(() -> new IssueReportNotFoundException("Không tìm thấy báo cáo sự cố"));
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public void resolveReport(Long reportId, Long managerUserId) {
        if (managerUserId == null) {
            throw new AccessDeniedException("Chưa đăng nhập");
        }
        RoomIssueReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new IssueReportNotFoundException("Không tìm thấy báo cáo sự cố"));
        if (report.getStatus() == IssueStatus.RESOLVED) {
            return;
        }
        report.setStatus(IssueStatus.RESOLVED);
        report.setResolvedByUserId(managerUserId);
        report.setResolvedAt(LocalDateTime.now());
        reportRepository.save(report);
    }

    public static class IssueReportNotFoundException extends RuntimeException {
        public IssueReportNotFoundException(String message) {
            super(message);
        }
    }
}
