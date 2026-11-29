package com.studymate.group.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GroupCreateRequest {

    @NotBlank(message = "Tên nhóm không được để trống")
    @Size(max = 100, message = "Tên nhóm không quá 100 ký tự")
    private String name;

    @NotBlank(message = "Mã môn học không được để trống")
    @Size(max = 30, message = "Mã môn học không quá 30 ký tự")
    private String subjectCode;

    @NotBlank(message = "Tên môn học không được để trống")
    @Size(max = 120, message = "Tên môn học không quá 120 ký tự")
    private String subjectName;

    @Min(value = 2, message = "Số thành viên tối đa phải ít nhất 2")
    @Max(value = 50, message = "Số thành viên tối đa không quá 50")
    private int maxMembers = 10;

    @Size(max = 500, message = "Mô tả không quá 500 ký tự")
    private String description;
}
