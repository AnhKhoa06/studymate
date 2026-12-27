package com.studymate.group.service;

import com.studymate.group.dto.SchedulePollCreateRequest;
import com.studymate.group.dto.SchedulePollDto;
import com.studymate.group.dto.SchedulePollOptionDto;

import java.util.List;

public interface GroupPollService {

    List<SchedulePollDto> getPolls(Long groupId, Long viewerUserId);

    SchedulePollDto createPoll(Long groupId, Long creatorUserId, SchedulePollCreateRequest request);

    void submitVotes(Long groupId, Long pollId, Long userId, List<Long> selectedOptionIds);

    SchedulePollOptionDto finalizePoll(Long groupId, Long pollId, Long leaderId, Long optionId);

    class PollNotFoundException extends RuntimeException {
        public PollNotFoundException(String message) {
            super(message);
        }
    }
}
