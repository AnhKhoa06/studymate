package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.SubjectDto;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SubjectOverlapCriterion implements MatchCriterion {

    private static final int WEIGHT = 40;

    @Override
    public String name() {
        return "Môn học chung";
    }

    @Override
    public int weight() {
        return WEIGHT;
    }

    @Override
    public MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate) {
        Set<String> requesterSubjects = subjectKeys(requester);
        Set<String> candidateSubjects = subjectKeys(candidate);
        if (requesterSubjects.isEmpty() || candidateSubjects.isEmpty()) {
            return new MatchCriterionEvaluation(0.0, "Chưa đủ dữ liệu môn học để so sánh.");
        }

        Set<String> common = requesterSubjects.stream()
                .filter(candidateSubjects::contains)
                .collect(Collectors.toSet());
        int unionSize = requesterSubjects.size() + candidateSubjects.size() - common.size();
        double ratio = (double) common.size() / unionSize;
        return new MatchCriterionEvaluation(
                ratio,
                "Có " + common.size() + " môn chung trong tổng số " + unionSize + " môn khác nhau."
        );
    }

    private Set<String> subjectKeys(ProfileViewDto profile) {
        if (profile == null || profile.subjects() == null) {
            return Set.of();
        }
        return profile.subjects().stream()
                .filter(subject -> subject != null)
                .map(this::subjectKey)
                .filter(key -> !key.isEmpty())
                .collect(Collectors.toSet());
    }

    private String subjectKey(SubjectDto subject) {
        String code = normalize(subject.getSubjectCode());
        if (!code.isEmpty()) {
            return "code:" + code;
        }
        String name = normalize(subject.getSubjectName());
        return name.isEmpty() ? "" : "name:" + name;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }
}
