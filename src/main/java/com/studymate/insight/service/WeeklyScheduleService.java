package com.studymate.insight.service;

import com.studymate.insight.dto.WeeklyDayScheduleDto;
import com.studymate.insight.dto.WeeklyScheduleDto;
import com.studymate.insight.dto.WeeklyScheduleItemDto;
import com.studymate.insight.repository.ReminderQueryRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WeeklyScheduleService {

    private static final int DAYS_IN_WEEK = 7;

    private final ReminderQueryRepository reminderQueryRepository;

    public WeeklyScheduleService(ReminderQueryRepository reminderQueryRepository) {
        this.reminderQueryRepository = reminderQueryRepository;
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public WeeklyScheduleDto getWeeklySchedule(Long userId, LocalDate referenceDate) {
        return buildWeeklySchedule(userId, referenceDate, false);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public WeeklyScheduleDto getMiniWeeklySchedule(Long userId) {
        return buildWeeklySchedule(userId, LocalDate.now(), true);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public WeeklyScheduleDto getMiniWeeklySchedule(Long userId, LocalDate referenceDate) {
        return buildWeeklySchedule(userId, referenceDate, true);
    }

    private WeeklyScheduleDto buildWeeklySchedule(Long userId, LocalDate referenceDate, boolean includeAllStatuses) {
        if (userId == null) {
            throw new IllegalArgumentException("Không xác định được người dùng hiện tại");
        }
        LocalDate anchor = referenceDate != null ? referenceDate : LocalDate.now();
        LocalDate weekStart = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(DAYS_IN_WEEK - 1L);
        LocalDateTime rangeStart = weekStart.atStartOfDay();
        LocalDateTime rangeEndExclusive = weekEnd.plusDays(1L).atStartOfDay();

        List<WeeklyScheduleItemDto> items = includeAllStatuses
                ? reminderQueryRepository.findAllWeeklyBookingsForUser(userId, rangeStart, rangeEndExclusive)
                : reminderQueryRepository.findWeeklyBookingsForUser(userId, rangeStart, rangeEndExclusive);

        Map<LocalDate, List<WeeklyScheduleItemDto>> itemsByDate = new LinkedHashMap<>();
        for (int i = 0; i < DAYS_IN_WEEK; i++) {
            itemsByDate.put(weekStart.plusDays(i), new ArrayList<>());
        }
        for (WeeklyScheduleItemDto item : items) {
            LocalDate itemDate = item.startTime().toLocalDate();
            List<WeeklyScheduleItemDto> bucket = itemsByDate.get(itemDate);
            if (bucket != null) {
                bucket.add(item);
            }
        }

        LocalDate today = LocalDate.now();
        List<WeeklyDayScheduleDto> days = new ArrayList<>(DAYS_IN_WEEK);
        for (Map.Entry<LocalDate, List<WeeklyScheduleItemDto>> entry : itemsByDate.entrySet()) {
            LocalDate date = entry.getKey();
            days.add(new WeeklyDayScheduleDto(
                    date,
                    formatDayLabel(date.getDayOfWeek()),
                    date.equals(today),
                    entry.getValue()
            ));
        }

        return new WeeklyScheduleDto(
                weekStart,
                weekEnd,
                weekStart.minusWeeks(1),
                weekStart.plusWeeks(1),
                items.size(),
                days
        );
    }

    private String formatDayLabel(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> "Thứ Hai";
            case TUESDAY -> "Thứ Ba";
            case WEDNESDAY -> "Thứ Tư";
            case THURSDAY -> "Thứ Năm";
            case FRIDAY -> "Thứ Sáu";
            case SATURDAY -> "Thứ Bảy";
            case SUNDAY -> "Chủ Nhật";
        };
    }
}
