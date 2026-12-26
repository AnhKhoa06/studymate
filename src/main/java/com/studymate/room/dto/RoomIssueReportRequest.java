package com.studymate.room.dto;

import com.studymate.room.entity.IssueCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RoomIssueReportRequest {

    @NotNull(message = "Vui lòng chọn loại sự cố")
    private IssueCategory category;

    @NotBlank(message = "Vui lòng mô tả sự cố thiết bị")
    @Size(max = 500, message = "Mô tả tối đa 500 ký tự")
    private String description;
}
