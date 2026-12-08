package com.studymate.matching.service;

import com.studymate.matching.dto.CommonAvailabilityWindowDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Service
public class CommonAvailabilityService {

    private static final long MIN_WINDOW_MINUTES = 60;

    private final ProfileService profileService;

    public CommonAvailabilityService(ProfileService profileService) {
        this.profileService = profileService;
    }

    @PreAuthorize("isAuthenticated()")
    public List<CommonAvailabilityWindowDto> findCommonWindows(List<Long> memberUserIds, LocalDate date) {
        if (memberUserIds == null || memberUserIds.isEmpty() || date == null) {
            return List.of();
        }
        List<Long> uniqueMemberIds = memberUserIds.stream()
                .filter(userId -> userId != null)
                .distinct()
                .toList();
        if (uniqueMemberIds.isEmpty()) {
            return List.of();
        }

        int targetDay = date.getDayOfWeek().getValue();
        List<ProfileViewDto> profiles = profileService.getProfilesByUserIds(uniqueMemberIds);
        Map<Long, List<TimeRange>> memberRanges = extractMemberRanges(profiles, uniqueMemberIds, targetDay);
        if (memberRanges.isEmpty()) {
            return List.of();
        }

        List<CommonAvailabilityWindowDto> windows = calculateWindows(memberRanges, uniqueMemberIds.size());
        int maxMatchedMembers = windows.stream()
                .mapToInt(window -> window.matchedMemberCount())
                .max()
                .orElse(0);
        return windows.stream()
                .filter(window -> window.matchedMemberCount() == maxMatchedMembers)
                .sorted(Comparator.comparingLong((CommonAvailabilityWindowDto window) -> window.durationMinutes())
                        .reversed()
                        .thenComparing(window -> window.startTime()))
                .toList();
    }

    private Map<Long, List<TimeRange>> extractMemberRanges(
            List<ProfileViewDto> profiles,
            List<Long> requestedUserIds,
            int targetDay) {
        Set<Long> requestedIds = new HashSet<>(requestedUserIds);
        Map<Long, List<TimeRange>> result = new LinkedHashMap<>();
        for (ProfileViewDto profile : profiles) {
            if (profile == null || profile.userId() == null
                    || !requestedIds.contains(profile.userId())
                    || result.containsKey(profile.userId())) {
                continue;
            }
            List<TimeRange> dayRanges = new ArrayList<>();
            if (profile.availabilitySlots() != null) {
                for (AvailabilitySlotDto slot : profile.availabilitySlots()) {
                    if (isValidSlotForDay(slot, targetDay)) {
                        dayRanges.add(new TimeRange(slot.getStartTime(), slot.getEndTime()));
                    }
                }
            }
            if (!dayRanges.isEmpty()) {
                result.put(profile.userId(), mergeRanges(dayRanges));
            }
        }
        return result;
    }

    private boolean isValidSlotForDay(AvailabilitySlotDto slot, int targetDay) {
        return slot != null
                && slot.getDayOfWeek() != null
                && slot.getDayOfWeek() == targetDay
                && slot.getStartTime() != null
                && slot.getEndTime() != null
                && slot.getStartTime().isBefore(slot.getEndTime());
    }

    private List<TimeRange> mergeRanges(List<TimeRange> ranges) {
        List<TimeRange> sorted = ranges.stream()
                .sorted(Comparator.comparing((TimeRange range) -> range.start())
                        .thenComparing(range -> range.end()))
                .toList();
        List<TimeRange> merged = new ArrayList<>();
        TimeRange current = sorted.get(0);
        for (int i = 1; i < sorted.size(); i++) {
            TimeRange next = sorted.get(i);
            if (!next.start().isAfter(current.end())) {
                LocalTime end = next.end().isAfter(current.end()) ? next.end() : current.end();
                current = new TimeRange(current.start(), end);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private List<CommonAvailabilityWindowDto> calculateWindows(
            Map<Long, List<TimeRange>> memberRanges,
            int totalMemberCount) {
        TreeSet<LocalTime> boundaries = new TreeSet<>();
        for (List<TimeRange> ranges : memberRanges.values()) {
            for (TimeRange range : ranges) {
                boundaries.add(range.start());
                boundaries.add(range.end());
            }
        }

        List<LocalTime> points = new ArrayList<>(boundaries);
        int minimumOverlap = memberRanges.size() > 1 ? 2 : 1;
        List<CommonAvailabilityWindowDto> segments = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            LocalTime start = points.get(i);
            LocalTime end = points.get(i + 1);
            int matchedCount = countMembersAvailable(memberRanges, start, end);
            if (matchedCount >= minimumOverlap) {
                segments.add(new CommonAvailabilityWindowDto(start, end, matchedCount, totalMemberCount));
            }
        }

        List<CommonAvailabilityWindowDto> merged = mergeEqualAdjacentSegments(segments, totalMemberCount);
        return merged.stream()
                .filter(window -> window.durationMinutes() >= MIN_WINDOW_MINUTES)
                .toList();
    }

    private List<CommonAvailabilityWindowDto> mergeEqualAdjacentSegments(
            List<CommonAvailabilityWindowDto> segments,
            int totalMemberCount) {
        if (segments.isEmpty()) {
            return List.of();
        }
        List<CommonAvailabilityWindowDto> merged = new ArrayList<>();
        CommonAvailabilityWindowDto current = segments.get(0);
        for (int i = 1; i < segments.size(); i++) {
            CommonAvailabilityWindowDto next = segments.get(i);
            if (current.endTime().equals(next.startTime())
                    && current.matchedMemberCount() == next.matchedMemberCount()) {
                current = new CommonAvailabilityWindowDto(
                        current.startTime(), next.endTime(), current.matchedMemberCount(), totalMemberCount);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private int countMembersAvailable(
            Map<Long, List<TimeRange>> memberRanges,
            LocalTime start,
            LocalTime end) {
        int count = 0;
        for (List<TimeRange> ranges : memberRanges.values()) {
            boolean availableForWholeSegment = ranges.stream()
                    .anyMatch(range -> !range.start().isAfter(start) && !range.end().isBefore(end));
            if (availableForWholeSegment) {
                count++;
            }
        }
        return count;
    }

    private record TimeRange(LocalTime start, LocalTime end) {
    }
}
