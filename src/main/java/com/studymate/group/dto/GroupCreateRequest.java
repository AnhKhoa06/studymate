package com.studymate.group.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// DTO tao nhom moi — dung Buoc 3, khai bao som de compile san
public record GroupCreateRequest(

        @NotBlank(message = "Ten nhom khong duoc de trong")
        @Size(max = 100, message = "Ten nhom khong qua 100 ky tu")
        String name,

        @NotBlank(message = "Ma mon hoc khong duoc de trong")
        @Size(max = 30, message = "Ma mon hoc khong qua 30 ky tu")
        String subjectCode,

        @NotBlank(message = "Ten mon hoc khong duoc de trong")
        @Size(max = 120, message = "Ten mon hoc khong qua 120 ky tu")
        String subjectName,

        @Min(value = 2, message = "So thanh vien toi da phai it nhat 2")
        @Max(value = 50, message = "So thanh vien toi da khong qua 50")
        int maxMembers,

        @Size(max = 500, message = "Mo ta khong qua 500 ky tu")
        String description
) {
}
