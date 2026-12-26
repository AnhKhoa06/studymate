package com.studymate.room.controller;

import com.studymate.common.security.SecurityUtils;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.room.dto.BookingCreateRequest;
import com.studymate.room.dto.BookingDto;
import com.studymate.room.dto.RoomIssueReportRequest;
import com.studymate.room.dto.RoomSlotDto;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.IssueCategory;
import com.studymate.room.service.BookingService;
import com.studymate.room.service.ReputationService;
import com.studymate.room.service.RoomIssueReportService;
import com.studymate.room.service.RoomService;
import com.studymate.room.state.InvalidBookingStateException;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Controller
@RequestMapping("/bookings")
@PreAuthorize("hasRole('STUDENT')")
public class StudentBookingController {

    private static final int PAGE_SIZE = 10;

    private final BookingService bookingService;
    private final RoomService roomService;
    private final GroupService groupService;
    private final ReputationService reputationService;
    private final RoomIssueReportService issueReportService;

    public StudentBookingController(BookingService bookingService,
                                    RoomService roomService,
                                    GroupService groupService,
                                    ReputationService reputationService,
                                    RoomIssueReportService issueReportService) {
        this.bookingService = bookingService;
        this.roomService = roomService;
        this.groupService = groupService;
        this.reputationService = reputationService;
        this.issueReportService = issueReportService;
    }

    @GetMapping
    public String viewBookings(@RequestParam(name = "status", required = false) BookingStatus status,
                               @RequestParam(name = "roomId", required = false) Long roomId,
                               @RequestParam(name = "groupId", required = false) Long groupId,
                               @RequestParam(name = "date", required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                               @RequestParam(name = "startTime", required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
                               @RequestParam(name = "endTime", required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
                               @RequestParam(name = "checkInId", required = false) Long checkInId,
                               @RequestParam(name = "code", required = false) String checkInCode,
                               @RequestParam(name = "page", defaultValue = "0") int page,
                               Model model) {
        Long userId = requireCurrentUserId();
        if (!model.containsAttribute("bookingForm")) {
            BookingCreateRequest form = new BookingCreateRequest();
            form.setRoomId(roomId);
            form.setGroupId(groupId);
            if (date != null) {
                if (startTime != null && endTime != null && endTime.isAfter(startTime)) {
                    form.setStartTime(date.atTime(startTime));
                    form.setEndTime(date.atTime(endTime));
                } else {
                    form.setStartTime(date.atTime(8, 0));
                    form.setEndTime(date.atTime(10, 0));
                }
            }
            model.addAttribute("bookingForm", form);
        }
        model.addAttribute("prefillCheckInId", checkInId);
        model.addAttribute("prefillCheckInCode", checkInCode != null ? checkInCode.trim() : "");
        populateModel(model, userId, status, page);
        return "room/bookings";
    }

    @GetMapping("/room-slots")
    @ResponseBody
    public List<RoomSlotDto> roomSlots(@RequestParam("roomId") Long roomId,
                                       @RequestParam("date")
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        DateTimeFormatter hhmm = DateTimeFormatter.ofPattern("HH:mm");
        List<RoomSlotDto> slots = new ArrayList<>();
        bookingService.findDailySchedulesForRooms(List.of(roomId), date)
                .getOrDefault(roomId, List.of())
                .forEach(b -> slots.add(new RoomSlotDto(b.startTime().format(hhmm), b.endTime().format(hhmm))));
        slots.addAll(bookingService.findBlockedSlotsForRooms(List.of(roomId), date)
                .getOrDefault(roomId, List.of()));
        slots.sort(Comparator.comparing(RoomSlotDto::start));
        return slots;
    }

    @PostMapping
    public String createBooking(@Valid @ModelAttribute("bookingForm") BookingCreateRequest form,
                                BindingResult bindingResult,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        if (!bindingResult.hasErrors()) {
            try {
                BookingDto created = bookingService.createBooking(userId, form);
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã gửi yêu cầu đặt phòng " + created.roomCode() + " (chờ quản lý duyệt).");
                return "redirect:/bookings";
            } catch (BookingService.BookingConflictException
                     | BookingService.RoomUnavailableException
                     | RoomService.RoomNotFoundException
                     | ReputationService.LowReputationException
                     | IllegalArgumentException ex) {
                bindingResult.reject("booking.error", ex.getMessage());
            }
        }
        populateModel(model, userId, null, 0);
        return "room/bookings";
    }

    @PostMapping("/{id}/check-in")
    public String checkIn(@PathVariable("id") Long id,
                          @RequestParam("code") String code,
                          @RequestParam(name = "status", required = false) BookingStatus status,
                          @RequestParam(name = "page", defaultValue = "0") int page,
                          RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        try {
            BookingDto checkedIn = bookingService.checkInByStudent(id, userId, code);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Check-in phòng " + checkedIn.roomCode() + " thành công!");
        } catch (BookingService.BookingNotFoundException
                 | InvalidBookingStateException
                 | IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addRedirectParams(redirectAttributes, status, page);
        return "redirect:/bookings";
    }

    @PostMapping("/{id}/cancel")
    public String cancelBooking(@PathVariable("id") Long id,
                                @RequestParam(name = "status", required = false) BookingStatus status,
                                @RequestParam(name = "page", defaultValue = "0") int page,
                                RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        try {
            bookingService.cancelBooking(id, userId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đặt phòng thành công.");
        } catch (BookingService.BookingNotFoundException | InvalidBookingStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addRedirectParams(redirectAttributes, status, page);
        return "redirect:/bookings";
    }

    @PostMapping("/{id}/complete")
    public String completeBooking(@PathVariable("id") Long id,
                                  @RequestParam(name = "status", required = false) BookingStatus status,
                                  @RequestParam(name = "page", defaultValue = "0") int page,
                                  RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        try {
            BookingDto completed = bookingService.completeBooking(id, userId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã trả phòng " + completed.roomCode() + " thành công. Phòng hiện đã trống cho nhóm khác.");
        } catch (BookingService.BookingNotFoundException | InvalidBookingStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addRedirectParams(redirectAttributes, status, page);
        return "redirect:/bookings";
    }

    @PostMapping("/{id}/issues")
    public String reportIssue(@PathVariable("id") Long id,
                              @Valid @ModelAttribute RoomIssueReportRequest issueForm,
                              BindingResult bindingResult,
                              @RequestParam(name = "status", required = false) BookingStatus status,
                              @RequestParam(name = "page", defaultValue = "0") int page,
                              RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        if (bindingResult.hasErrors()) {
            String message = bindingResult.getAllErrors().get(0).getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage",
                    message != null ? message : "Thông tin báo cáo sự cố không hợp lệ");
            addRedirectParams(redirectAttributes, status, page);
            return "redirect:/bookings";
        }
        try {
            issueReportService.createReport(id, userId, issueForm);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi báo cáo sự cố thiết bị tới quản lý phòng.");
        } catch (BookingService.BookingNotFoundException
                 | IllegalStateException
                 | IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addRedirectParams(redirectAttributes, status, page);
        return "redirect:/bookings";
    }

    @PostMapping("/{id}/delete")
    public String deleteBookingHistory(@PathVariable("id") Long id,
                                       @RequestParam(name = "status", required = false) BookingStatus status,
                                       @RequestParam(name = "page", defaultValue = "0") int page,
                                       RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        try {
            bookingService.deleteBookingHistory(id, userId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa bản ghi khỏi lịch sử đặt phòng.");
        } catch (BookingService.BookingNotFoundException | InvalidBookingStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addRedirectParams(redirectAttributes, status, page);
        return "redirect:/bookings";
    }

    private void addRedirectParams(RedirectAttributes redirectAttributes, BookingStatus status, int page) {
        if (status != null) {
            redirectAttributes.addAttribute("status", status.name());
        }
        if (page > 0) {
            redirectAttributes.addAttribute("page", page);
        }
    }

    private void populateModel(Model model, Long userId, BookingStatus status, int page) {
        int safePage = Math.max(0, page);
        Pageable pageable = PageRequest.of(safePage, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"));

        List<GroupSummaryDto> myGroups = groupService.getMyGroups(userId, PageRequest.of(0, 50)).getContent();
        List<GroupSummaryDto> myLeaderGroups = myGroups.stream()
                .filter(g -> userId.equals(g.leaderId()))
                .toList();
        List<Long> myGroupIds = myGroups.stream()
                .map(GroupSummaryDto::id)
                .toList();

        Page<BookingDto> bookingsPage = bookingService.findStudentAndGroupBookings(
                userId, myGroupIds, status, pageable);

        model.addAttribute("bookingsPage", bookingsPage);
        model.addAttribute("availableRooms", roomService.listAvailableRoomsForSelection());
        model.addAttribute("myLeaderGroups", myLeaderGroups);
        model.addAttribute("statuses", BookingStatus.values());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("reputationScore", reputationService.getScore(userId));
        model.addAttribute("reputationLogs", reputationService.getRecentLogs(userId));
        model.addAttribute("issueCategories", IssueCategory.values());
        model.addAttribute("now", LocalDateTime.now());
    }

    private Long requireCurrentUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Chưa đăng nhập"));
    }
}
