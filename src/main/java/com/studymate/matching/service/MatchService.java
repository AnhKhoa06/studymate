package com.studymate.matching.service;

import com.studymate.matching.criterion.MatchCriterion;
import com.studymate.matching.criterion.MatchCriterionEvaluation;
import com.studymate.matching.dto.MatchCriterionScoreDto;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.SubjectDto;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class MatchService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final List<WeightedCriterion> criteria;

    public MatchService(List<MatchCriterion> criteria) {
        if (criteria == null || criteria.isEmpty()) {
            throw new IllegalArgumentException("Cần có ít nhất một tiêu chí matching");
        }
        Set<String> names = new HashSet<>();
        long totalWeight = 0;
        for (MatchCriterion criterion : criteria) {
            if (criterion == null || criterion.name() == null || criterion.name().isBlank()
                    || criterion.weight() <= 0 || !names.add(criterion.name())) {
                throw new IllegalArgumentException("Tiêu chí matching phải có tên duy nhất và trọng số dương");
            }
            totalWeight += criterion.weight();
        }
        if (totalWeight > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Tổng trọng số tiêu chí matching vượt giới hạn");
        }
        this.criteria = allocatePoints(criteria, totalWeight);
    }

    @PreAuthorize("isAuthenticated()")
    public MatchResultDto calculateMatch(ProfileViewDto requester, ProfileViewDto candidate) {
        if (requester == null || candidate == null) {
            throw new IllegalArgumentException("Cần có đầy đủ hồ sơ để tính điểm matching");
        }

        List<MatchCriterionScoreDto> details = new ArrayList<>();
        int totalScore = 0;
        for (WeightedCriterion weightedCriterion : criteria) {
            MatchCriterionEvaluation evaluation = weightedCriterion.criterion().evaluate(requester, candidate);
            if (evaluation == null || !Double.isFinite(evaluation.ratio())
                    || evaluation.ratio() < 0.0 || evaluation.ratio() > 1.0
                    || evaluation.explanation() == null) {
                throw new IllegalStateException(
                        "Tiêu chí matching trả kết quả không hợp lệ: " + weightedCriterion.criterion().name()
                );
            }
            int score = (int) Math.round(weightedCriterion.maxScore() * evaluation.ratio());
            totalScore += score;
            details.add(new MatchCriterionScoreDto(
                    weightedCriterion.criterion().name(),
                    score,
                    weightedCriterion.maxScore(),
                    evaluation.explanation()
            ));
        }

        return new MatchResultDto(
                candidate.userId(),
                candidate.fullName(),
                candidate.faculty(),
                candidate.className(),
                totalScore,
                List.copyOf(details),
                candidate.academicLevel() != null ? candidate.academicLevel().getLabel() : null,
                candidate.studyGoal() != null ? candidate.studyGoal().getLabel() : null,
                formatSubjects(candidate.subjects()),
                formatAvailabilitySlots(candidate.availabilitySlots()),
                candidate.bio()
        );
    }

    private List<String> formatSubjects(List<SubjectDto> subjects) {
        if (subjects == null || subjects.isEmpty()) {
            return List.of();
        }
        return subjects.stream()
                .filter(s -> s != null && ((s.getSubjectCode() != null && !s.getSubjectCode().isBlank())
                        || (s.getSubjectName() != null && !s.getSubjectName().isBlank())))
                .map(s -> {
                    String code = s.getSubjectCode() != null ? s.getSubjectCode().trim() : "";
                    String name = s.getSubjectName() != null ? s.getSubjectName().trim() : "";
                    if (!code.isEmpty() && !name.isEmpty()) {
                        return code + " · " + name;
                    }
                    return !name.isEmpty() ? name : code;
                })
                .toList();
    }

    private List<String> formatAvailabilitySlots(List<AvailabilitySlotDto> slots) {
        if (slots == null || slots.isEmpty()) {
            return List.of();
        }
        return slots.stream()
                .filter(a -> a != null && a.getDayOfWeek() != null && a.getStartTime() != null && a.getEndTime() != null)
                .sorted(Comparator.comparingInt(AvailabilitySlotDto::getDayOfWeek)
                        .thenComparing(AvailabilitySlotDto::getStartTime))
                .map(a -> formatDay(a.getDayOfWeek()) + " (" + a.getStartTime().format(TIME_FMT)
                        + "–" + a.getEndTime().format(TIME_FMT) + ")")
                .toList();
    }

    private String formatDay(int dayOfWeek) {
        return switch (dayOfWeek) {
            case 1 -> "Thứ 2";
            case 2 -> "Thứ 3";
            case 3 -> "Thứ 4";
            case 4 -> "Thứ 5";
            case 5 -> "Thứ 6";
            case 6 -> "Thứ 7";
            case 7 -> "Chủ nhật";
            default -> "Thứ " + dayOfWeek;
        };
    }

    private List<WeightedCriterion> allocatePoints(List<MatchCriterion> criteria, long totalWeight) {
        List<WeightedCriterion> allocations = criteria.stream()
                .map(criterion -> {
                    long scaledWeight = (long) criterion.weight() * 100;
                    return new WeightedCriterion(
                            criterion,
                            (int) (scaledWeight / totalWeight),
                            scaledWeight % totalWeight
                    );
                })
                .sorted(Comparator.comparingLong((WeightedCriterion weighted) -> weighted.remainder()).reversed()
                        .thenComparing(weighted -> weighted.criterion().name()))
                .toList();

        int pointsLeft = 100 - allocations.stream()
                .mapToInt(weighted -> weighted.maxScore())
                .sum();
        List<WeightedCriterion> adjusted = new ArrayList<>(allocations.size());
        for (int i = 0; i < allocations.size(); i++) {
            WeightedCriterion allocation = allocations.get(i);
            int extraPoint = i < pointsLeft ? 1 : 0;
            adjusted.add(new WeightedCriterion(
                    allocation.criterion(),
                    allocation.maxScore() + extraPoint,
                    allocation.remainder()
            ));
        }
        adjusted.sort(Comparator.comparing(weighted -> weighted.criterion().name()));
        return List.copyOf(adjusted);
    }

    private record WeightedCriterion(MatchCriterion criterion, int maxScore, long remainder) {
    }
}
