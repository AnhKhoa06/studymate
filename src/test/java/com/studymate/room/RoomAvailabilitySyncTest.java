package com.studymate.room;

import com.studymate.room.dto.RoomDto;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomBlock;
import com.studymate.room.entity.RoomClassSchedule;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.RoomBlockRepository;
import com.studymate.room.repository.RoomClassScheduleRepository;
import com.studymate.room.repository.RoomRepository;
import com.studymate.room.service.RoomAvailabilityGuard;
import com.studymate.room.service.RoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoomAvailabilitySyncTest {

    private RoomBlockRepository blockRepository;
    private RoomClassScheduleRepository scheduleRepository;
    private RoomRepository roomRepository;
    private BookingRepository bookingRepository;
    private RoomAvailabilityGuard availabilityGuard;
    private RoomService roomService;

    @BeforeEach
    void setUp() {
        blockRepository = mock(RoomBlockRepository.class);
        scheduleRepository = mock(RoomClassScheduleRepository.class);
        roomRepository = mock(RoomRepository.class);
        bookingRepository = mock(BookingRepository.class);
        availabilityGuard = new RoomAvailabilityGuard(blockRepository, scheduleRepository);
        roomService = new RoomService(roomRepository, bookingRepository, availabilityGuard);
    }

    @Test
    @DisplayName("findUnavailableRoomIds trả về phòng bị khóa và phòng trùng lịch học, giữ nguyên phòng trống")
    void findUnavailableRoomIds_excludesBlockedAndScheduledRooms() {
        LocalDate date = LocalDate.of(2026, 12, 7); // Thứ Hai (dayOfWeek = 1)
        LocalDateTime start = date.atTime(9, 0);
        LocalDateTime end = date.atTime(11, 0);

        Room blockedRoom = roomWithId(1L, "A1-101");
        Room scheduledRoom = roomWithId(2L, "A1-102");
        Room nonOverlappingScheduleRoom = roomWithId(3L, "A1-103");

        RoomBlock block = new RoomBlock();
        block.setRoom(blockedRoom);
        block.setStartTime(date.atTime(8, 0));
        block.setEndTime(date.atTime(10, 0));

        RoomClassSchedule overlappingSchedule = new RoomClassSchedule();
        overlappingSchedule.setRoom(scheduledRoom);
        overlappingSchedule.setDayOfWeek(1);
        overlappingSchedule.setStartDate(date.minusDays(7));
        overlappingSchedule.setEndDate(date.plusDays(7));
        overlappingSchedule.setStartTime(LocalTime.of(9, 30));
        overlappingSchedule.setEndTime(LocalTime.of(11, 30));

        RoomClassSchedule afternoonSchedule = new RoomClassSchedule();
        afternoonSchedule.setRoom(nonOverlappingScheduleRoom);
        afternoonSchedule.setDayOfWeek(1);
        afternoonSchedule.setStartDate(date.minusDays(7));
        afternoonSchedule.setEndDate(date.plusDays(7));
        afternoonSchedule.setStartTime(LocalTime.of(13, 0));
        afternoonSchedule.setEndTime(LocalTime.of(15, 0));

        when(blockRepository.findOverlappingForRooms(List.of(1L, 2L, 3L), start, end))
                .thenReturn(List.of(block));
        when(scheduleRepository.findForRoomsOnDate(List.of(1L, 2L, 3L), 1, date))
                .thenReturn(List.of(overlappingSchedule, afternoonSchedule));

        Set<Long> unavailable = availabilityGuard.findUnavailableRoomIds(List.of(1L, 2L, 3L), start, end);

        assertThat(unavailable).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    @DisplayName("RoomService.findAvailableRooms loại bỏ phòng bị khóa và có lịch học trước khi trả về cho insight")
    void findAvailableRooms_filtersOutBlockedAndScheduledRooms() {
        LocalDate date = LocalDate.of(2026, 12, 7);
        LocalDateTime start = date.atTime(9, 0);
        LocalDateTime end = date.atTime(11, 0);

        RoomDto r1 = new RoomDto(1L, "A1-101", "A1", 10, "Bảng trắng", RoomStatus.AVAILABLE);
        RoomDto r2 = new RoomDto(2L, "A1-102", "A1", 10, "Máy chiếu", RoomStatus.AVAILABLE);
        RoomDto r3 = new RoomDto(3L, "A1-103", "A1", 12, "Máy chiếu", RoomStatus.AVAILABLE);

        when(roomRepository.findAvailableRooms(start, end, BookingStatus.ACTIVE_STATUSES, 4))
                .thenReturn(List.of(r1, r2, r3));

        RoomBlock block = new RoomBlock();
        block.setRoom(roomWithId(1L, "A1-101"));
        block.setStartTime(date.atTime(8, 30));
        block.setEndTime(date.atTime(10, 30));
        when(blockRepository.findOverlappingForRooms(List.of(1L, 2L, 3L), start, end))
                .thenReturn(List.of(block));

        RoomClassSchedule schedule = new RoomClassSchedule();
        schedule.setRoom(roomWithId(2L, "A1-102"));
        schedule.setDayOfWeek(1);
        schedule.setStartDate(date.minusDays(1));
        schedule.setEndDate(date.plusDays(1));
        schedule.setStartTime(LocalTime.of(7, 0));
        schedule.setEndTime(LocalTime.of(9, 30));
        when(scheduleRepository.findForRoomsOnDate(eq(List.of(1L, 2L, 3L)), eq(1), any(LocalDate.class)))
                .thenReturn(List.of(schedule));

        List<RoomDto> result = roomService.findAvailableRooms(start, end, 4);

        assertThat(result).containsExactly(r3);
    }

    private Room roomWithId(Long id, String code) {
        Room r = new Room();
        r.setId(id);
        r.setCode(code);
        return r;
    }
}
