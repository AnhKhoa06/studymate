package com.studymate.room.dto;

// Khung giờ phòng đã có nhóm đặt, chỉ gồm giờ để không lộ thông tin nhóm khác
public record RoomSlotDto(String start, String end) {
}