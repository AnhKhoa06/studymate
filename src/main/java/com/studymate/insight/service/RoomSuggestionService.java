package com.studymate.insight.service;

import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.insight.dto.CommonTimeWindowDto;
import com.studymate.insight.dto.RoomSuggestionDto;
import com.studymate.insight.dto.RoomSuggestionRequest;
import com.studymate.insight.dto.RoomSuggestionResultDto;
import com.studymate.room.dto.RoomDto;
import com.studymate.room.service.RoomService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class RoomSuggestionService {

    private static final int MAX_SUGGESTIONS = 5;
    private static final int MAX_EVALUATED_WINDOWS = 3;
    private static final long STANDARD_SESSION_MINUTES = 120L;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");

    private final GroupService groupService;
    private final RoomService roomService;
    private final GroupCommonAvailabilityProvider availabilityProvider;

    public RoomSuggestionService(
            GroupService groupService,
            RoomService roomService,
            GroupCommonAvailabilityProvider availabilityProvider) {
        this.groupService = groupService;
        this.roomService = roomService;
        this.availabilityProvider = availabilityProvider;
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public RoomSuggestionResultDto suggestRooms(Long currentUserId, RoomSuggestionRequest request) {
        if (currentUserId == null || request == null || request.getGroupId() == null || request.getDate() == null) {
            throw new IllegalArgumentException("Thông tin tìm gợi ý phòng chưa đầy đủ");
        }
        Long groupId = request.getGroupId();
        if (!groupService.isGroupMember(currentUserId, groupId)) {
            throw new AccessDeniedException("Bạn không phải thành viên của nhóm học này");
        }

        GroupSummaryDto group = groupService.findById(groupId)
                .orElseThrow(() -> new GroupService.GroupNotFoundException("Không tìm thấy nhóm học"));
        List<Long> memberIds = groupService.getMemberUserIds(groupId);
        int totalMembers = Math.max(1, memberIds.isEmpty() ? group.currentMemberCount() : memberIds.size());
        int minCapacity = Math.max(1, group.currentMemberCount());

        validatePreferredTimeRange(request.getPreferredStartTime(), request.getPreferredEndTime());

        LocalDate targetDate = request.getDate();
        List<CommonTimeWindowDto> commonWindows = availabilityProvider.findCommonWindows(memberIds, targetDate);

        List<CandidateWindow> candidateWindows = buildCandidateWindows(
                request.getPreferredStartTime(),
                request.getPreferredEndTime(),
                commonWindows,
                totalMembers
        );

        if (candidateWindows.isEmpty()) {
            return new RoomSuggestionResultDto(
                    group,
                    targetDate,
                    commonWindows,
                    List.of(),
                    "Nhóm chưa có khung giờ rảnh chung từ 60 phút trở lên trong ngày này. Hãy nhập giờ dự kiến hoặc cập nhật giờ rảnh trong hồ sơ."
            );
        }

        List<String> requestedEquipment = parseEquipmentTokens(request.getRequiredEquipment());
        Map<Long, RoomSuggestionDto> bestByRoomId = new LinkedHashMap<>();

        for (CandidateWindow window : candidateWindows) {
            LocalDateTime startDateTime = LocalDateTime.of(targetDate, window.startTime());
            LocalDateTime endDateTime = LocalDateTime.of(targetDate, window.endTime());
            List<RoomDto> availableRooms = roomService.findAvailableRooms(startDateTime, endDateTime, minCapacity);

            for (RoomDto room : availableRooms) {
                RoomSuggestionDto scored = scoreRoom(
                        room, targetDate, window, group, minCapacity, requestedEquipment);
                RoomSuggestionDto existing = bestByRoomId.get(room.id());
                if (existing == null || scored.score() > existing.score()) {
                    bestByRoomId.put(room.id(), scored);
                }
            }
        }

        List<RoomSuggestionDto> ranked = bestByRoomId.values().stream()
                .sorted(Comparator.comparingInt(RoomSuggestionDto::score).reversed()
                        .thenComparingInt(s -> Math.abs(s.capacity() - minCapacity))
                        .thenComparing(RoomSuggestionDto::roomCode))
                .limit(MAX_SUGGESTIONS)
                .toList();

        String notice = ranked.isEmpty()
                ? "Không có phòng trống đủ " + minCapacity + " chỗ trong các khung giờ đã xét."
                : null;

        return new RoomSuggestionResultDto(group, targetDate, commonWindows, ranked, notice);
    }

    private void validatePreferredTimeRange(LocalTime start, LocalTime end) {
        if ((start == null) != (end == null)) {
            throw new IllegalArgumentException("Vui lòng nhập đủ giờ bắt đầu và giờ kết thúc dự kiến");
        }
        if (start != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("Giờ kết thúc dự kiến phải sau giờ bắt đầu");
        }
    }

    private List<CandidateWindow> buildCandidateWindows(
            LocalTime preferredStart,
            LocalTime preferredEnd,
            List<CommonTimeWindowDto> commonWindows,
            int totalMembers) {
        if (preferredStart != null && preferredEnd != null) {
            int matched = commonWindows.stream()
                    .filter(w -> !w.startTime().isAfter(preferredStart) && !w.endTime().isBefore(preferredEnd))
                    .mapToInt(CommonTimeWindowDto::matchedMemberCount)
                    .max()
                    .orElse(0);
            return List.of(new CandidateWindow(preferredStart, preferredEnd, matched, totalMembers, matched == 0));
        }

        List<CandidateWindow> candidates = new ArrayList<>();
        for (CommonTimeWindowDto window : commonWindows) {
            if (window.durationMinutes() > STANDARD_SESSION_MINUTES) {
                // Tách ca chuẩn 2 giờ đầu khung rảnh để tránh bỏ lỡ phòng có lịch bận ở cuối buổi
                candidates.add(new CandidateWindow(
                        window.startTime(),
                        window.startTime().plusMinutes(STANDARD_SESSION_MINUTES),
                        window.matchedMemberCount(),
                        window.totalMemberCount(),
                        false
                ));
                if (window.durationMinutes() >= STANDARD_SESSION_MINUTES * 2) {
                    candidates.add(new CandidateWindow(
                            window.endTime().minusMinutes(STANDARD_SESSION_MINUTES),
                            window.endTime(),
                            window.matchedMemberCount(),
                            window.totalMemberCount(),
                            false
                    ));
                }
            } else {
                candidates.add(new CandidateWindow(
                        window.startTime(),
                        window.endTime(),
                        window.matchedMemberCount(),
                        window.totalMemberCount(),
                        false
                ));
            }
            if (candidates.size() >= MAX_EVALUATED_WINDOWS) {
                break;
            }
        }
        return candidates;
    }

    private RoomSuggestionDto scoreRoom(
            RoomDto room,
            LocalDate date,
            CandidateWindow window,
            GroupSummaryDto group,
            int minCapacity,
            List<String> requestedEquipment) {
        List<String> reasons = new ArrayList<>();

        // 1. Khớp sức chứa (tối đa 35 điểm)
        int waste = Math.max(0, room.capacity() - minCapacity);
        int capacityScore;
        if (waste <= 2) {
            capacityScore = 35;
        } else if (waste <= 6) {
            capacityScore = 28;
        } else if (waste <= 12) {
            capacityScore = 20;
        } else {
            capacityScore = 12;
        }
        reasons.add("Sức chứa " + room.capacity() + " chỗ phù hợp với nhóm "
                + minCapacity + "/" + group.maxMembers() + " thành viên");

        // 2. Khớp thiết bị (tối đa 30 điểm)
        int equipmentScore = scoreEquipment(room.equipment(), requestedEquipment, reasons);

        // 3. Khớp giờ rảnh chung & độ dài buổi học (tối đa 35 điểm)
        int timeScore = scoreTimeWindow(window, reasons);

        int totalScore = Math.min(100, capacityScore + equipmentScore + timeScore);

        return new RoomSuggestionDto(
                room.id(),
                room.code(),
                room.building(),
                room.capacity(),
                room.equipment(),
                date,
                window.startTime(),
                window.endTime(),
                totalScore,
                window.matchedMemberCount(),
                window.totalMemberCount(),
                reasons
        );
    }

    private int scoreEquipment(String roomEquipment, List<String> requestedTokens, List<String> reasons) {
        if (requestedTokens.isEmpty()) {
            if (roomEquipment != null && !roomEquipment.isBlank()) {
                reasons.add("Trang bị sẵn: " + roomEquipment);
            }
            return 30;
        }

        String normalizedRoomEquip = normalizeText(roomEquipment);
        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String req : requestedTokens) {
            if (normalizedRoomEquip.contains(normalizeText(req))) {
                matched.add(req);
            } else {
                missing.add(req);
            }
        }

        if (!matched.isEmpty()) {
            reasons.add("Đáp ứng thiết bị: " + String.join(", ", matched));
        }
        if (!missing.isEmpty()) {
            reasons.add("Thiếu thiết bị yêu cầu: " + String.join(", ", missing));
        }
        return (int) Math.round(30.0 * matched.size() / requestedTokens.size());
    }

    private int scoreTimeWindow(CandidateWindow window, List<String> reasons) {
        long minutes = java.time.Duration.between(window.startTime(), window.endTime()).toMinutes();
        int durationScore;
        if (minutes >= 120) {
            durationScore = 15;
        } else if (minutes >= 90) {
            durationScore = 11;
        } else if (minutes >= 60) {
            durationScore = 7;
        } else {
            durationScore = 3;
        }

        int attendanceScore;
        String timeRange = window.startTime().format(TIME_FORMATTER) + " - " + window.endTime().format(TIME_FORMATTER);
        if (!window.manualFallback() && window.matchedMemberCount() > 0) {
            attendanceScore = (int) Math.round(20.0 * window.matchedMemberCount() / Math.max(1, window.totalMemberCount()));
            reasons.add("Khớp giờ rảnh chung " + timeRange + " (" + window.matchedMemberCount()
                    + "/" + window.totalMemberCount() + " thành viên)");
        } else {
            attendanceScore = 10;
            reasons.add("Phòng trống trong khung giờ dự kiến " + timeRange + " (" + minutes + " phút)");
        }
        return attendanceScore + durationScore;
    }

    private List<String> parseEquipmentTokens(String rawEquipment) {
        if (rawEquipment == null || rawEquipment.isBlank()) {
            return List.of();
        }
        String[] parts = rawEquipment.split("[,;]");
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                tokens.add(trimmed);
            }
        }
        return tokens;
    }

    private String normalizeText(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(decomposed)
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private record CandidateWindow(
            LocalTime startTime,
            LocalTime endTime,
            int matchedMemberCount,
            int totalMemberCount,
            boolean manualFallback
    ) {
    }
}
