package com.studymate.matching.criterion;

import com.studymate.user.dto.ProfileViewDto;

public interface MatchCriterion {

    String name();

    int weight();

    MatchCriterionEvaluation evaluate(ProfileViewDto requester, ProfileViewDto candidate);
}
