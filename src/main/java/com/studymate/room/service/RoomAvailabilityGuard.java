package com.studymate.room.service;

import com.studymate.room.dto.RoomSlotDto;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomBlock;
import com.studymate.room.entity.RoomClassSchedule;
import com.studymate.room.repository.RoomBlockRepository;
import com.studymate.room.repository.RoomClassScheduleRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RoomAvailabilityGuard {

    private static final int MAX_BOOKING_DAYS = 31;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RoomBlockRepository blockRepository;
    private final RoomClassScheduleRepository scheduleRepository;

    public RoomAvailabilityGuard(RoomBlockRepository blockRepository,
                                 RoomClassScheduleRepository scheduleRepository) {
        this.blockRepository = blockRepository;
        this.scheduleRepository = scheduleRepository;
    }

    // Ném BookingConflictException nếu khung giờ trùng với khóa phòng hoặc lịch học chính khóa
    @Transactional(readOnly = true)
    public void assertNotBlocked(Room room, LocalDateTime start, LocalDateTime end) {
        List<RoomBlock> blocks = blockRepository.findOverlapping(room.getId(), start, end);
        if (!blocks.isEmpty()) {
            RoomBlock b = blocks.get(0);
            throw new BookingService.BookingConflictException(
                    "Phòng " + room.getCode() + " đang bị khóa từ " + b.getStartTime().format(FULL)
                            + " đến " + b.getEndTime().format(FULL) + " (" + b.getReason()
                            + "). Vui lòng chọn khung giờ khác.");
        }

        LocalDate fromDate = start.toLocalDate();
        LocalDate toDate = end.toLocalDate();
        if (ChronoUnit.DAYS.between(fromDate, toDate) > MAX_BOOKING_DAYS) {
            throw new IllegalArgumentException("Mỗi lần đặt phòng tối đa " + MAX_BOOKING_DAYS + " ngày");
        }
        List<RoomClassSchedule> schedules = scheduleRepository.findInRange(room.getId(), fromDate, toDate);
        if (schedules.isEmpty()) {
            return;
        }
        for (LocalDate d = fromDate; !d.isAfter(toDate); d = d.plusDays(1)) {
            for (RoomClassSchedule s : schedules) {
                if (s.getDayOfWeek() != d.getDayOfWeek().getValue()
                        || d.isBefore(s.getStartDate()) || d.isAfter(s.getEndDate())) {
                    continue;
                }
                LocalDateTime classStart = d.atTime(s.getStartTime());
                LocalDateTime classEnd = d.atTime(s.getEndTime());
                if (classStart.isBefore(end) && classEnd.isAfter(start)) {
                    throw new BookingService.BookingConflictException(
                            "Phòng " + room.getCode() + " có lịch học \"" + s.getSubject() + "\" từ "
                                    + s.getStartTime().format(HHMM) + " đến " + s.getEndTime().format(HHMM)
                                    + " ngày " + d.format(DAY) + ". Vui lòng chọn khung giờ khác.");
                }
            }
        }
    }

    // Các khung giờ bị khóa hoặc có lớp trong ngày, gom theo phòng (chỉ trả giờ, không lộ chi tiết)
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Map<Long, List<RoomSlotDto>> findBusySlots(Collection<Long> roomIds, LocalDate date) {
        if (roomIds == null || roomIds.isEmpty() || date == null) {
            return Collections.emptyMap();
        }
        LocalDateTime dayStart = date.atStartOfDay();
        LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
        Map<Long, List<RoomSlotDto>> result = new HashMap<>();

        for (RoomBlock b : blockRepository.findOverlappingForRooms(roomIds, dayStart, dayEnd)) {
            LocalDateTime s = b.getStartTime().isBefore(dayStart) ? dayStart : b.getStartTime();
            LocalDateTime e = b.getEndTime().isAfter(dayEnd) ? dayEnd : b.getEndTime();
            result.computeIfAbsent(b.getRoom().getId(), k -> new ArrayList<>())
                    .add(new RoomSlotDto(s.format(HHMM), e.equals(dayEnd) ? "24:00" : e.format(HHMM)));
        }
        for (RoomClassSchedule s : scheduleRepository.findForRoomsOnDate(
                roomIds, date.getDayOfWeek().getValue(), date)) {
            result.computeIfAbsent(s.getRoom().getId(), k -> new ArrayList<>())
                    .add(new RoomSlotDto(s.getStartTime().format(HHMM), s.getEndTime().format(HHMM)));
        }
        result.values().forEach(list -> list.sort(Comparator.comparing(RoomSlotDto::start)));
        return result;
    }
}