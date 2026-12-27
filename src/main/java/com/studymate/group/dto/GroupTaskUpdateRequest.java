package com.studymate.group.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
public class GroupTaskUpdateRequest {

    @NotBlank(message = "Nội dung công việc không được để trống")
    @Size(max = 255, message = "Nội dung công việc tối đa 255 ký tự")
    private String title;

    private Long assigneeUserId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dueDate;
}
