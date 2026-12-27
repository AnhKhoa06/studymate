package com.studymate.group.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class SchedulePollCreateRequest {

    @NotBlank(message = "Tiêu đề bình chọn không được để trống")
    @Size(max = 200, message = "Tiêu đề tối đa 200 ký tự")
    private String title;

    private List<SchedulePollOptionRequest> options = new ArrayList<>();
}
