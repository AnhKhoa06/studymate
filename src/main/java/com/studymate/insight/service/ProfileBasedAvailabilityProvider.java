package com.studymate.insight.service;

import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.ProfileService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * Cài đặt tạm lấy khung giờ rảnh chung từ ProfileService của các thành viên trong nhóm
 * trong lúc chờ module matching (CommonAvailabilityService) của Khương merge.
 */
@Component
public class ProfileBasedAvailabilityProvider implements GroupCommonAvailabilityProvider {

    private static final long MIN_WINDOW_MINUTES = 60L;

    private final ProfileService profileService;

    public ProfileBasedAvailabilityProvider(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Override
    public List<CommonTimeWindowDto> findCommonWindows(List<Long> memberUserIds, LocalDate date) {
        if (memberUserIds == null || memberUserIds.isEmpty() || date == null) {
            return List.of();
        }

        int targetDayOfWeek = date.getDayOfWeek().getValue();
        List<ProfileViewDto> profiles = profileService.getProfilesByUserIds(memberUserIds);
        if (profiles.isEmpty()) {
            return List.of();
        }

        List<List<TimeRange>> memberRanges = extractMemberRangesForDay(profiles, targetDayOfWeek);
        if (memberRanges.isEmpty()) {
            return List.of();
        }

        int totalMembers = memberUserIds.size();
        List<CommonTimeWindowDto> windows = computeMergedOverlapWindows(memberRanges, totalMembers);

        // Ưu tiên khung giờ đông thành viên trùng nhau nhất, rồi đến thời lượng dài nhất
        windows.sort(Comparator.comparingInt(CommonTimeWindowDto::matchedMemberCount).reversed()
                .thenComparingLong(CommonTimeWindowDto::durationMinutes).reversed()
                .thenComparing(CommonTimeWindowDto::startTime));
        return windows;
    }

    private List<List<TimeRange>> extractMemberRangesForDay(List<ProfileViewDto> profiles, int targetDayOfWeek) {
        List<List<TimeRange>> result = new ArrayList<>();
        for (ProfileViewDto profile : profiles) {
            if (profile.availabilitySlots() == null || profile.availabilitySlots().isEmpty()) {
                continue;
            }
            List<TimeRange> dayRanges = new ArrayList<>();
            for (AvailabilitySlotDto slot : profile.availabilitySlots()) {
                if (slot.getDayOfWeek() != null
                        && slot.getDayOfWeek() == targetDayOfWeek
                        && slot.getStartTime() != null
                        && slot.getEndTime() != null
                        && slot.getEndTime().isAfter(slot.getStartTime())) {
                    dayRanges.add(new TimeRange(slot.getStartTime(), slot.getEndTime()));
                }
            }
            if (!dayRanges.isEmpty()) {
                result.add(mergeAdjacentOrOverlapping(dayRanges));
            }
        }
        return result;
    }

    private List<TimeRange> mergeAdjacentOrOverlapping(List<TimeRange> ranges) {
        List<TimeRange> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparing(TimeRange::start).thenComparing(TimeRange::end));

        List<TimeRange> merged = new ArrayList<>();
        TimeRange current = sorted.get(0);
        for (int i = 1; i < sorted.size(); i++) {
            TimeRange next = sorted.get(i);
            if (!next.start().isAfter(current.end())) {
                LocalTime maxEnd = next.end().isAfter(current.end()) ? next.end() : current.end();
                current = new TimeRange(current.start(), maxEnd);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    // Quét các mốc thời gian để tìm đoạn liên tiếp có số thành viên rảnh đồng thời cao nhất
    private List<CommonTimeWindowDto> computeMergedOverlapWindows(
            List<List<TimeRange>> memberRanges,
            int totalMembers) {
        TreeSet<LocalTime> boundaries = new TreeSet<>();
        for (List<TimeRange> ranges : memberRanges) {
            for (TimeRange r : ranges) {
                boundaries.add(r.start());
                boundaries.add(r.end());
            }
        }

        List<LocalTime> points = new ArrayList<>(boundaries);
        int minRequiredOverlap = memberRanges.size() > 1 ? 2 : 1;

        List<CommonTimeWindowDto> elementary = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            LocalTime segStart = points.get(i);
            LocalTime segEnd = points.get(i + 1);
            int overlapCount = countMembersCovering(memberRanges, segStart, segEnd);
            if (overlapCount >= minRequiredOverlap) {
                elementary.add(new CommonTimeWindowDto(segStart, segEnd, overlapCount, totalMembers));
            }
        }

        if (elementary.isEmpty()) {
            return List.of();
        }

        // Gộp các đoạn liền kề có cùng số thành viên trùng và lọc đoạn >= 60 phút
        List<CommonTimeWindowDto> merged = new ArrayList<>();
        CommonTimeWindowDto current = elementary.get(0);
        for (int i = 1; i < elementary.size(); i++) {
            CommonTimeWindowDto next = elementary.get(i);
            if (current.endTime().equals(next.startTime())
                    && current.matchedMemberCount() == next.matchedMemberCount()) {
                current = new CommonTimeWindowDto(
                        current.startTime(), next.endTime(), current.matchedMemberCount(), totalMembers);
            } else {
                if (current.durationMinutes() >= MIN_WINDOW_MINUTES) {
                    merged.add(current);
                }
                current = next;
            }
        }
        if (current.durationMinutes() >= MIN_WINDOW_MINUTES) {
            merged.add(current);
        }

        // Nếu có khung trùng tất cả thành viên có lịch thì ưu tiên giữ nhóm khung đó
        int maxCount = merged.stream()
                .mapToInt(CommonTimeWindowDto::matchedMemberCount)
                .max()
                .orElse(0);
        if (maxCount > 0) {
            return merged.stream()
                    .filter(w -> w.matchedMemberCount() == maxCount)
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }
        return merged;
    }

    private int countMembersCovering(List<List<TimeRange>> memberRanges, LocalTime start, LocalTime end) {
        int count = 0;
        for (List<TimeRange> ranges : memberRanges) {
            for (TimeRange r : ranges) {
                if (!r.start().isAfter(start) && !r.end().isBefore(end)) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    private record TimeRange(LocalTime start, LocalTime end) {
    }
}
