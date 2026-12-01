package com.studymate.insight;

import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.insight.dto.RoomSuggestionRequest;
import com.studymate.insight.dto.RoomSuggestionResultDto;
import com.studymate.insight.service.GroupCommonAvailabilityProvider;
import com.studymate.insight.service.RoomSuggestionService;
import com.studymate.room.dto.RoomDto;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.service.RoomService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RoomSuggestionServiceTest {

    private GroupService groupService;
    private RoomService roomService;
    private GroupCommonAvailabilityProvider availabilityProvider;
    private RoomSuggestionService suggestionService;

    @BeforeEach
    void setUp() {
        groupService = mock(GroupService.class);
        roomService = mock(RoomService.class);
        availabilityProvider = mock(GroupCommonAvailabilityProvider.class);
        suggestionService = new RoomSuggestionService(groupService, roomService, availabilityProvider);
    }

    @Test
    @DisplayName("Từ chối người ngoài nhóm tìm gợi ý phòng cho nhóm khác")
    void suggestRooms_nonMember_throwsAccessDenied() {
        when(groupService.isGroupMember(99L, 10L)).thenReturn(false);

        RoomSuggestionRequest request = new RoomSuggestionRequest();
        request.setGroupId(10L);
        request.setDate(LocalDate.of(2026, 12, 20));

        assertThatThrownBy(() -> suggestionService.suggestRooms(99L, request))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(roomService, availabilityProvider);
    }

    @Test
    @DisplayName("Xếp hạng phòng đúng sức chứa và đủ thiết bị lên đầu kèm lý do tiếng Việt, giới hạn top 5")
    void suggestRooms_ranksByCapacityEquipmentAndCommonAvailability() {
        Long userId = 1L;
        Long groupId = 10L;
        LocalDate date = LocalDate.of(2026, 12, 20);
        GroupSummaryDto group = new GroupSummaryDto(groupId, "Nhóm OOP", "INT2204", "OOP", 6, 4, userId);

        when(groupService.isGroupMember(userId, groupId)).thenReturn(true);
        when(groupService.findById(groupId)).thenReturn(Optional.of(group));
        when(groupService.getMemberUserIds(groupId)).thenReturn(List.of(1L, 2L, 3L, 4L));
        when(availabilityProvider.findCommonWindows(List.of(1L, 2L, 3L, 4L), date)).thenReturn(List.of(
                new CommonTimeWindowDto(LocalTime.of(14, 0), LocalTime.of(16, 0), 4, 4)
        ));

        LocalDateTime start = LocalDateTime.of(date, LocalTime.of(14, 0));
        LocalDateTime end = LocalDateTime.of(date, LocalTime.of(16, 0));
        when(roomService.findAvailableRooms(start, end, 4)).thenReturn(List.of(
                new RoomDto(1L, "A1-401", "A1", 40, "Bảng trắng", RoomStatus.AVAILABLE),
                new RoomDto(2L, "B1-101", "B1", 6, "Máy chiếu, Bảng trắng", RoomStatus.AVAILABLE),
                new RoomDto(3L, "B1-102", "B1", 6, "Bảng trắng", RoomStatus.AVAILABLE),
                new RoomDto(4L, "C1-201", "C1", 10, "Máy chiếu, Bảng trắng", RoomStatus.AVAILABLE),
                new RoomDto(5L, "C1-202", "C1", 12, "Máy chiếu", RoomStatus.AVAILABLE),
                new RoomDto(6L, "D1-301", "D1", 15, "Điều hòa", RoomStatus.AVAILABLE)
        ));

        RoomSuggestionRequest request = new RoomSuggestionRequest();
        request.setGroupId(groupId);
        request.setDate(date);
        request.setRequiredEquipment("Máy chiếu, Bảng trắng");

        RoomSuggestionResultDto result = suggestionService.suggestRooms(userId, request);

        assertThat(result.suggestions()).hasSize(5);
        assertThat(result.suggestions().get(0).roomCode()).isEqualTo("B1-101");
        assertThat(result.suggestions().get(0).score()).isEqualTo(100);
        assertThat(result.suggestions().get(0).reasons())
                .anyMatch(r -> r.contains("Sức chứa 6 chỗ"))
                .anyMatch(r -> r.contains("Đáp ứng thiết bị: Máy chiếu, Bảng trắng"))
                .anyMatch(r -> r.contains("Khớp giờ rảnh chung 14:00 - 16:00 (4/4 thành viên)"));
        assertThat(result.suggestions().get(1).roomCode()).isEqualTo("C1-201");
    }

    @Test
    @DisplayName("Trả thông báo rõ ràng khi chưa có giờ rảnh chung và không nhập giờ dự kiến")
    void suggestRooms_noCommonWindowsAndNoPreferredTime_returnsNotice() {
        Long userId = 1L;
        Long groupId = 10L;
        LocalDate date = LocalDate.of(2026, 12, 21);

        when(groupService.isGroupMember(userId, groupId)).thenReturn(true);
        when(groupService.findById(groupId)).thenReturn(Optional.of(
                new GroupSummaryDto(groupId, "Nhóm Mạng", "INT2205", "Mạng máy tính", 5, 3, userId)));
        when(groupService.getMemberUserIds(groupId)).thenReturn(List.of(1L, 2L, 3L));
        when(availabilityProvider.findCommonWindows(List.of(1L, 2L, 3L), date)).thenReturn(List.of());

        RoomSuggestionRequest request = new RoomSuggestionRequest();
        request.setGroupId(groupId);
        request.setDate(date);

        RoomSuggestionResultDto result = suggestionService.suggestRooms(userId, request);

        assertThat(result.suggestions()).isEmpty();
        assertThat(result.noticeMessage()).contains("chưa có khung giờ rảnh chung");
        verifyNoInteractions(roomService);
    }

    @Test
    @DisplayName("Cho phép dùng khung giờ dự kiến khi thành viên chưa có giờ rảnh chung")
    void suggestRooms_manualPreferredWindow_queriesAvailableRooms() {
        Long userId = 1L;
        Long groupId = 10L;
        LocalDate date = LocalDate.of(2026, 12, 22);

        when(groupService.isGroupMember(userId, groupId)).thenReturn(true);
        when(groupService.findById(groupId)).thenReturn(Optional.of(
                new GroupSummaryDto(groupId, "Nhóm AI", "INT3401", "Trí tuệ nhân tạo", 4, 2, userId)));
        when(groupService.getMemberUserIds(groupId)).thenReturn(List.of(1L, 2L));
        when(availabilityProvider.findCommonWindows(List.of(1L, 2L), date)).thenReturn(List.of());
        when(roomService.findAvailableRooms(
                eq(LocalDateTime.of(date, LocalTime.of(9, 0))),
                eq(LocalDateTime.of(date, LocalTime.of(11, 0))),
                eq(2)))
                .thenReturn(List.of(new RoomDto(8L, "E1-101", "E1", 4, "Bảng trắng", RoomStatus.AVAILABLE)));

        RoomSuggestionRequest request = new RoomSuggestionRequest();
        request.setGroupId(groupId);
        request.setDate(date);
        request.setPreferredStartTime(LocalTime.of(9, 0));
        request.setPreferredEndTime(LocalTime.of(11, 0));

        RoomSuggestionResultDto result = suggestionService.suggestRooms(userId, request);

        assertThat(result.suggestions()).hasSize(1);
        assertThat(result.suggestions().get(0).roomCode()).isEqualTo("E1-101");
        assertThat(result.suggestions().get(0).reasons())
                .anyMatch(r -> r.contains("09:00 - 11:00"));
    }

    @Test
    @DisplayName("Từ chối khi chỉ nhập giờ bắt đầu hoặc giờ kết thúc không hợp lệ")
    void suggestRooms_invalidPreferredTimeRange_throwsIllegalArgument() {
        when(groupService.isGroupMember(1L, 10L)).thenReturn(true);
        when(groupService.findById(10L)).thenReturn(Optional.of(
                new GroupSummaryDto(10L, "Nhóm OOP", "INT2204", "OOP", 5, 2, 1L)));
        when(groupService.getMemberUserIds(10L)).thenReturn(List.of(1L, 2L));

        RoomSuggestionRequest request = new RoomSuggestionRequest();
        request.setGroupId(10L);
        request.setDate(LocalDate.of(2026, 12, 22));
        request.setPreferredStartTime(LocalTime.of(15, 0));
        request.setPreferredEndTime(LocalTime.of(14, 0));

        assertThatThrownBy(() -> suggestionService.suggestRooms(1L, request))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(roomService, availabilityProvider);
    }
}
