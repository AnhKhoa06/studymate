package com.studymate.insight.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@NoArgsConstructor
public class RoomSuggestionRequest {

    @NotNull(message = "Vui lòng chọn nhóm học")
    private Long groupId;

    @NotNull(message = "Vui lòng chọn ngày học")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    @Size(max = 120, message = "Danh sách thiết bị tối đa 120 ký tự")
    private String requiredEquipment;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime preferredStartTime;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime preferredEndTime;
}
