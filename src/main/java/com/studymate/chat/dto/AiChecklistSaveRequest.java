package com.studymate.chat.dto;

import com.studymate.group.dto.GroupTaskCreateRequest;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class AiChecklistSaveRequest {

    private List<GroupTaskCreateRequest> tasks = new ArrayList<>();

    private boolean postSummaryToChat = true;
}
