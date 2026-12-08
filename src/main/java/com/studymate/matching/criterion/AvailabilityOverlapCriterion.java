package com.studymate.matching.criterion;

import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AvailabilityOverlapCriterion implements MatchCriterion {

    private static final int WEIGHT = 30;

    @Override
    public String name() {
        return "Giờ rảnh chung";
    }

    @Override
    public int weight() {
        return WEIGHT;
    }

    @Override
    public MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate) {
        Map<Integer, List<TimeRange>> requesterRanges = rangesByDay(requester);
        Map<Integer, List<TimeRange>> candidateRanges = rangesByDay(candidate);
        long requesterMinutes = totalMinutes(requesterRanges);
        long candidateMinutes = totalMinutes(candidateRanges);
        if (requesterMinutes == 0 || candidateMinutes == 0) {
            return new MatchCriterionEvaluation(0.0, "Chưa đủ dữ liệu giờ rảnh để so sánh.");
        }

        long overlapMinutes = 0;
        for (Map.Entry<Integer, List<TimeRange>> entry : requesterRanges.entrySet()) {
            List<TimeRange> otherDayRanges = candidateRanges.get(entry.getKey());
            if (otherDayRanges != null) {
                overlapMinutes += intersectionMinutes(entry.getValue(), otherDayRanges);
            }
        }

        long unionMinutes = requesterMinutes + candidateMinutes - overlapMinutes;
        double ratio = unionMinutes == 0 ? 0.0 : (double) overlapMinutes / unionMinutes;
        return new MatchCriterionEvaluation(
                ratio,
                "Có " + overlapMinutes + " phút trùng trong " + unionMinutes + " phút giờ rảnh hợp lại mỗi tuần."
        );
    }

    private Map<Integer, List<TimeRange>> rangesByDay(ProfileViewDto profile) {
        Map<Integer, List<TimeRange>> ranges = new HashMap<>();
        if (profile == null || profile.availabilitySlots() == null) {
            return ranges;
        }
        for (AvailabilitySlotDto slot : profile.availabilitySlots()) {
            if (slot == null || slot.getDayOfWeek() == null
                    || slot.getDayOfWeek() < 1 || slot.getDayOfWeek() > 7
                    || slot.getStartTime() == null || slot.getEndTime() == null
                    || !slot.getStartTime().isBefore(slot.getEndTime())) {
                continue;
            }
            ranges.computeIfAbsent(slot.getDayOfWeek(), ignored -> new ArrayList<>())
                    .add(new TimeRange(slot.getStartTime(), slot.getEndTime()));
        }
        ranges.replaceAll((day, dayRanges) -> mergeRanges(dayRanges));
        return ranges;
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

    private long totalMinutes(Map<Integer, List<TimeRange>> ranges) {
        return ranges.values().stream()
                .flatMap(dayRanges -> dayRanges.stream())
                .mapToLong(range -> Duration.between(range.start(), range.end()).toMinutes())
                .sum();
    }

    private long intersectionMinutes(List<TimeRange> first, List<TimeRange> second) {
        int firstIndex = 0;
        int secondIndex = 0;
        long minutes = 0;
        while (firstIndex < first.size() && secondIndex < second.size()) {
            TimeRange left = first.get(firstIndex);
            TimeRange right = second.get(secondIndex);
            LocalTime start = left.start().isAfter(right.start()) ? left.start() : right.start();
            LocalTime end = left.end().isBefore(right.end()) ? left.end() : right.end();
            if (start.isBefore(end)) {
                minutes += Duration.between(start, end).toMinutes();
            }
            if (!left.end().isAfter(right.end())) {
                firstIndex++;
            } else {
                secondIndex++;
            }
        }
        return minutes;
    }

    private record TimeRange(LocalTime start, LocalTime end) {
    }
}
