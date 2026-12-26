package com.studymate.user.service;

import com.studymate.common.security.SecurityUtils;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.insight.dto.WeeklyDayScheduleDto;
import com.studymate.insight.dto.WeeklyScheduleDto;
import com.studymate.insight.dto.WeeklyScheduleItemDto;
import com.studymate.insight.service.WeeklyScheduleService;
import com.studymate.matching.dto.AiMatchSearchPlan;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.matching.service.MatchService;
import com.studymate.matching.service.MatchingAiSearchService;
import com.studymate.room.dto.RoomDto;
import com.studymate.room.service.RoomService;
import com.studymate.user.dto.AssistantActionDto;
import com.studymate.user.dto.AssistantCardDto;
import com.studymate.user.dto.AssistantIntent;
import com.studymate.user.dto.AssistantOutcome;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.AssistantStructuredResponseDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.StructuredChecklistDto;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.entity.AiRequestType;
import com.studymate.user.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Điều phối Trợ lý AI StudyMate theo chuẩn "Chứng minh giá trị & Xử lý lỗi":
 * - Khóa phạm vi bằng AssistantIntentRouter (Domain Guardrail)
 * - Grounding dữ liệu thật từ Service của các module (không tạo circular dependency với AssistantService)
 * - Xử lý Case 1 (thiếu dữ liệu / hết phòng -> báo rõ & gợi ý thay thế)
 * - Xử lý Case 2 (trả extractedParams / checklistItems để người dùng chỉnh sửa trực tiếp)
 */
@Service
public class StudyAssistantOrchestrator {

    private static final DateTimeFormatter DATE_VN = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_ISO = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("HH:mm");

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "Chiều mai từ 14h đến 16h còn phòng nào cho 6 người có máy chiếu không?",
            "Tuần này mình có lịch học nhóm nào?",
            "Tìm bạn học môn OOP rảnh thứ 4 hoặc thứ 6",
            "Lập lộ trình ôn thi môn Phát triển phần mềm hướng đối tượng trong 2 giờ cho nhóm 4 bạn"
    );

    private final AssistantService assistantService;
    private final AssistantIntentRouter intentRouter;
    private final ProfileService profileService;
    private final AcademicCatalogService academicCatalogService;
    private final WeeklyScheduleService weeklyScheduleService;
    private final RoomService roomService;
    private final MatchingAiSearchService matchingAiSearchService;
    private final MatchService matchService;
    private final GroupService groupService;

    public StudyAssistantOrchestrator(
            AssistantService assistantService,
            AssistantIntentRouter intentRouter,
            ProfileService profileService,
            AcademicCatalogService academicCatalogService,
            WeeklyScheduleService weeklyScheduleService,
            RoomService roomService,
            MatchingAiSearchService matchingAiSearchService,
            MatchService matchService,
            GroupService groupService) {
        this.assistantService = assistantService;
        this.intentRouter = intentRouter;
        this.profileService = profileService;
        this.academicCatalogService = academicCatalogService;
        this.weeklyScheduleService = weeklyScheduleService;
        this.roomService = roomService;
        this.matchingAiSearchService = matchingAiSearchService;
        this.matchService = matchService;
        this.groupService = groupService;
    }

    public AssistantStructuredResponseDto ask(Long userId, String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập câu hỏi cho trợ lý AI");
        }
        String cleanQuestion = question.trim();
        ProfileViewDto profile = loadProfileSafely(userId);
        List<String> userSubjects = extractSubjectLabels(profile);

        AssistantIntent intent = intentRouter.classify(cleanQuestion, userSubjects);
        // Hybrid Guardrail: cau hoi mo ho khong dinh tu khoa cam ro rang -> nho Gemini phan loai y dinh
        if (intent == AssistantIntent.OUT_OF_SCOPE
                && !intentRouter.isHardBlocked(cleanQuestion)
                && !intentRouter.isSocialSmallTalk(cleanQuestion)
                && cleanQuestion.length() >= 8) {
            intent = classifyAmbiguousWithLlm(userId, cleanQuestion);
        }

        return switch (intent) {
            case OUT_OF_SCOPE -> handleOutOfScope(cleanQuestion);
            case ROOM_SEARCH -> handleRoomSearch(userId, cleanQuestion);
            case MY_SCHEDULE -> handleMySchedule(userId, cleanQuestion);
            case PARTNER_FIND -> handlePartnerFind(userId, cleanQuestion, profile);
            case GROUP_CHECKLIST -> handleChecklistFromAsk(userId, cleanQuestion);
            case STUDY_PLAN -> handleStudyPlan(userId, cleanQuestion, profile);
        };
    }

    public AssistantStructuredResponseDto summarizeChecklist(Long userId, String groupName, List<String> lines) {
        List<String> cleanLines = lines == null
                ? List.of()
                : lines.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).toList();
        if (cleanLines.isEmpty()) {
            return new AssistantStructuredResponseDto(
                    AssistantIntent.GROUP_CHECKLIST,
                    AssistantIntent.GROUP_CHECKLIST.getLabel(),
                    AssistantOutcome.NO_DATA,
                    "Chưa có nội dung thảo luận để tổng hợp thành checklist.",
                    "Case 1 — Thiếu dữ liệu đầu vào: Hãy dán ít nhất 1–2 dòng trao đổi của nhóm để AI tách đầu việc.",
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(AssistantActionDto.secondary("Mở Chat nhóm", "/chat")),
                    List.of("Minh vẽ sơ đồ lớp trước thứ 5\nLan kiểm tra Spring Security\nHuy chuẩn bị slide demo"),
                    Map.of("groupName", groupName != null && !groupName.isBlank() ? groupName.trim() : "Nhóm học"),
                    List.of()
            );
        }

        StructuredChecklistDto result = assistantService.extractStructuredChecklist(userId, groupName, cleanLines);
        String notice = result.rateLimited()
                ? "Bạn đã dùng hết lượt AI trong giờ — đang dùng checklist dự phòng. Bạn vẫn có thể sửa từng mục bên dưới."
                : (result.fallbackUsed()
                ? "Đang hiển thị checklist dự phòng. Bạn có thể chỉnh sửa, thêm hoặc xóa từng đầu việc trước khi sao chép."
                : "Bạn có thể chỉnh sửa trực tiếp từng đầu việc bên dưới nếu AI tóm tắt chưa sát ý nhóm.");

        return new AssistantStructuredResponseDto(
                AssistantIntent.GROUP_CHECKLIST,
                AssistantIntent.GROUP_CHECKLIST.getLabel(),
                result.fallbackUsed() ? AssistantOutcome.FALLBACK : AssistantOutcome.SUCCESS,
                "Đã tổng hợp " + result.items().size() + " đầu việc cho " + result.groupName() + ":",
                notice,
                result.fallbackUsed(),
                result.rateLimited(),
                result.createdAt(),
                List.of(),
                List.of(AssistantActionDto.secondary("Mở Chat nhóm để gửi", "/chat")),
                List.of(),
                Map.of("groupName", result.groupName()),
                result.items()
        );
    }

    /**
     * Case 2 (Human-in-the-loop): Người dùng chỉnh sửa trực tiếp tham số tìm phòng AI vừa tách rồi chạy lại.
     */
    public AssistantStructuredResponseDto refineRoomSearch(Long userId,
                                                           LocalDate date,
                                                           LocalTime startTime,
                                                           LocalTime endTime,
                                                           Integer minCapacity,
                                                           String equipment,
                                                           String building) {
        if (date == null || startTime == null || endTime == null) {
            throw new IllegalArgumentException("Vui lòng chọn đầy đủ ngày, giờ bắt đầu và giờ kết thúc.");
        }
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu.");
        }
        if (minCapacity != null && minCapacity < 1) {
            throw new IllegalArgumentException("Sức chứa tối thiểu phải lớn hơn 0.");
        }

        AssistantIntentRouter.RoomSearchCriteria criteria = new AssistantIntentRouter.RoomSearchCriteria(
                date,
                startTime,
                endTime,
                minCapacity,
                equipment != null ? equipment.trim() : "",
                building != null ? building.trim().toUpperCase() : "",
                true,
                true
        );
        return executeRoomSearch(userId, criteria, true, null);
    }

    /**
     * Case 2 (Human-in-the-loop): Người dùng chỉnh sửa trực tiếp Khoa / Môn học AI vừa tách rồi tìm lại bạn học.
     */
    public AssistantStructuredResponseDto refinePartnerSearch(Long userId, String faculty, String subject) {
        if (isStaffRole()) {
            return buildStudentOnlyNotice(AssistantIntent.PARTNER_FIND,
                    "Tính năng ghép đôi bạn học dành cho tài khoản Sinh viên.");
        }
        ProfileViewDto requester = loadProfileSafely(userId);
        String cleanFaculty = faculty != null ? faculty.trim() : "";
        String cleanSubject = subject != null ? subject.trim() : "";
        return executePartnerSearch(userId, requester, cleanFaculty, cleanSubject, null, true, null);
    }

    // =========================================================================
    // 1. OUT OF SCOPE (Domain Guardrail)
    // =========================================================================

    private AssistantStructuredResponseDto handleOutOfScope(String question) {
        if (intentRouter.isThanksOrAck(question)) {
            return new AssistantStructuredResponseDto(
                    AssistantIntent.OUT_OF_SCOPE,
                    "Trợ lý StudyMate",
                    AssistantOutcome.SUCCESS,
                    "Không có chi! Rất vui được hỗ trợ bạn. Khi nào cần tìm phòng học trống, xem lịch nhóm, tìm bạn học hay lập lộ trình ôn thi, cứ nhắn mình nhé!",
                    null,
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(),
                    List.of(),
                    Map.of(),
                    List.of()
            );
        }
        if (intentRouter.isFarewell(question)) {
            return new AssistantStructuredResponseDto(
                    AssistantIntent.OUT_OF_SCOPE,
                    "Trợ lý StudyMate",
                    AssistantOutcome.SUCCESS,
                    "Tạm biệt bạn! Chúc bạn và nhóm học tập thật hiệu quả. Hẹn gặp lại trên StudyMate nhé!",
                    null,
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(),
                    List.of(),
                    Map.of(),
                    List.of()
            );
        }
        if (intentRouter.isGreetingOnly(question)) {
            String answer = "Chào bạn! Mình là Trợ lý StudyMate. Mình có thể hỗ trợ bạn ngay các việc sau:\n"
                    + "• Tìm phòng học trống theo ngày, giờ, sức chứa và thiết bị\n"
                    + "• Kiểm tra lịch học nhóm tuần này của bạn\n"
                    + "• Gợi ý bạn học phù hợp theo môn và khung giờ rảnh\n"
                    + "• Tóm tắt thảo luận nhóm thành checklist có thể chỉnh sửa\n"
                    + "• Lập lộ trình ôn thi / phân công buổi học nhóm";
            return new AssistantStructuredResponseDto(
                    AssistantIntent.OUT_OF_SCOPE,
                    "Trợ lý StudyMate",
                    AssistantOutcome.SUCCESS,
                    answer,
                    "Chọn nhanh một gợi ý bên dưới hoặc nhập yêu cầu của bạn để bắt đầu nhé!",
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(),
                    DEFAULT_SUGGESTIONS,
                    Map.of(),
                    List.of()
            );
        }

        String answer = "Xin lỗi, câu hỏi này nằm ngoài phạm vi hỗ trợ của Trợ lý StudyMate. "
                + "Mình chỉ hỗ trợ tra cứu phòng trống, lịch học nhóm, tìm bạn học, tóm tắt checklist và lập kế hoạch học tập.";

        return new AssistantStructuredResponseDto(
                AssistantIntent.OUT_OF_SCOPE,
                AssistantIntent.OUT_OF_SCOPE.getLabel(),
                AssistantOutcome.OUT_OF_SCOPE,
                answer,
                "Ràng buộc phạm vi (Guardrail): Không trả lời nội dung ngoài StudyMate để đảm bảo chính xác và an toàn.",
                false,
                false,
                LocalDateTime.now(),
                List.of(),
                List.of(),
                DEFAULT_SUGGESTIONS,
                Map.of(),
                List.of()
        );
    }

    // =========================================================================
    // 2. ROOM SEARCH (Bước 1: Gemini JSON Extraction -> Bước 2: DB Grounding -> Bước 3: Gemini RAG Tư vấn)
    // =========================================================================

    private AssistantStructuredResponseDto handleRoomSearch(Long userId, String question) {
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();
        AssistantIntentRouter.RoomSearchCriteria fallbackCriteria =
                intentRouter.extractRoomCriteria(question, today, nowTime);

        String extractionPrompt = buildRoomExtractionPrompt(question, today);
        String llmJson = assistantService.tryCallLlmIfAllowed(userId, extractionPrompt);
        AssistantIntentRouter.RoomSearchCriteria criteria = (llmJson != null && !llmJson.isBlank())
                ? intentRouter.parseRoomCriteriaFromJson(llmJson, fallbackCriteria)
                : fallbackCriteria;

        return executeRoomSearch(userId, criteria, false, question);
    }

    private AssistantStructuredResponseDto executeRoomSearch(Long userId,
                                                             AssistantIntentRouter.RoomSearchCriteria criteria,
                                                             boolean refinedByUser,
                                                             String originalQuestion) {
        Map<String, Object> extracted = buildRoomExtractedParams(criteria);
        LocalDateTime startDateTime = LocalDateTime.of(criteria.date(), criteria.startTime());
        LocalDateTime endDateTime = LocalDateTime.of(criteria.date(), criteria.endTime());

        if (endDateTime.isBefore(LocalDateTime.now())) {
            LocalDate tomorrow = LocalDate.now().plusDays(1);
            return new AssistantStructuredResponseDto(
                    AssistantIntent.ROOM_SEARCH,
                    AssistantIntent.ROOM_SEARCH.getLabel(),
                    AssistantOutcome.NO_DATA,
                    "Khung giờ " + formatSlot(criteria.date(), criteria.startTime(), criteria.endTime())
                            + " đã trôi qua nên không thể đặt phòng.",
                    "Bạn có thể đổi sang ngày " + tomorrow.format(DATE_VN) + " ngay trong khung chỉnh sửa bên dưới.",
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(AssistantActionDto.secondary("Xem danh sách phòng", "/rooms")),
                    List.of("Ngày mai từ " + criteria.startTime().format(TIME_HM) + " đến "
                            + criteria.endTime().format(TIME_HM) + " còn phòng trống không?"),
                    extracted,
                    List.of()
            );
        }

        Long defaultLeaderGroupId = findFirstLeaderGroupId(userId);
        List<RoomDto> baseAvailable = roomService.findAvailableRooms(startDateTime, endDateTime, criteria.minCapacity());
        List<RoomDto> filtered = filterRoomsByBuildingAndEquipment(baseAvailable, criteria);

        if (!filtered.isEmpty()) {
            List<RoomDto> topRooms = filtered.stream()
                    .sorted(Comparator.comparingInt((RoomDto r) ->
                                    criteria.minCapacity() != null ? Math.abs(r.capacity() - criteria.minCapacity()) : r.capacity())
                            .thenComparing(RoomDto::code))
                    .limit(5)
                    .toList();

            List<AssistantCardDto> cards = topRooms.stream()
                    .map(room -> toRoomCard(room, criteria.date(), criteria.startTime(), criteria.endTime(), defaultLeaderGroupId))
                    .toList();

            StringBuilder fallbackAnswer = new StringBuilder();
            fallbackAnswer.append(refinedByUser ? "Kết quả sau khi bạn điều chỉnh tiêu chí: tìm thấy " : "Tìm thấy ")
                    .append(filtered.size())
                    .append(" phòng trống cho khung giờ ")
                    .append(formatSlot(criteria.date(), criteria.startTime(), criteria.endTime()));
            if (criteria.minCapacity() != null) {
                fallbackAnswer.append(" (từ ").append(criteria.minCapacity()).append(" chỗ)");
            }
            if (!criteria.equipment().isEmpty()) {
                fallbackAnswer.append(", thiết bị: ").append(criteria.equipment());
            }
            if (!criteria.building().isEmpty()) {
                fallbackAnswer.append(", tòa ").append(criteria.building());
            }
            fallbackAnswer.append(". Hiển thị tối đa 5 phòng phù hợp nhất:");

            // Bước 3 (RAG): Nhờ Gemini tư vấn tự nhiên dựa trên đúng danh sách phòng thật từ DB
            String finalAnswer = fallbackAnswer.toString();
            boolean fallbackUsed = false;
            boolean rateLimited = false;
            if (!refinedByUser && originalQuestion != null && !originalQuestion.isBlank()) {
                String ragPrompt = buildRoomRagPrompt(originalQuestion, criteria, topRooms, filtered.size());
                AssistantResponseDto ragRes = assistantService.runPrompt(
                        userId,
                        AiRequestType.STUDY_QA,
                        "Tư vấn phòng trống: " + originalQuestion,
                        ragPrompt,
                        fallbackAnswer::toString
                );
                if (ragRes != null && ragRes.answer() != null && !ragRes.answer().isBlank()) {
                    finalAnswer = ragRes.answer();
                    fallbackUsed = ragRes.fallbackUsed();
                    rateLimited = ragRes.rateLimited();
                }
            }

            String notice = (!criteria.dateExplicit() || !criteria.timeExplicit()) && !refinedByUser
                    ? "AI tự suy diễn ngày/giờ mặc định. Nếu chưa đúng ý, bạn hãy chỉnh trực tiếp tiêu chí bên dưới và bấm Tìm lại."
                    : "Nếu muốn đổi giờ, sức chứa hoặc thiết bị, bạn có thể chỉnh trực tiếp bên dưới.";

            List<AssistantActionDto> actions = isStaffRole()
                    ? List.of(AssistantActionDto.secondary("Quản lý phòng", "/manager/rooms"))
                    : List.of(
                    AssistantActionDto.secondary("Xem lịch trống tất cả phòng", "/rooms"),
                    AssistantActionDto.secondary("Gợi ý phòng theo giờ chung nhóm", "/insight")
            );

            return new AssistantStructuredResponseDto(
                    AssistantIntent.ROOM_SEARCH,
                    AssistantIntent.ROOM_SEARCH.getLabel(),
                    AssistantOutcome.SUCCESS,
                    finalAnswer,
                    notice,
                    fallbackUsed,
                    rateLimited,
                    LocalDateTime.now(),
                    cards,
                    actions,
                    List.of(),
                    extracted,
                    List.of()
            );
        }

        // Case 1: Không tìm thấy phòng khớp hoàn toàn -> Báo rõ lý do & tìm phương án thay thế
        return buildNoRoomFoundResponse(criteria, baseAvailable, defaultLeaderGroupId, extracted);
    }

    private AssistantStructuredResponseDto buildNoRoomFoundResponse(
            AssistantIntentRouter.RoomSearchCriteria criteria,
            List<RoomDto> baseAvailableWithoutEquipFilter,
            Long defaultLeaderGroupId,
            Map<String, Object> extracted) {
        List<AssistantCardDto> alternativeCards = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        StringBuilder reason = new StringBuilder("Không tìm thấy phòng trống vào ")
                .append(formatSlot(criteria.date(), criteria.startTime(), criteria.endTime()));
        if (criteria.minCapacity() != null) {
            reason.append(" với sức chứa tối thiểu ").append(criteria.minCapacity()).append(" chỗ");
        }
        if (!criteria.equipment().isEmpty()) {
            reason.append(" có thiết bị \"").append(criteria.equipment()).append("\"");
        }
        if (!criteria.building().isEmpty()) {
            reason.append(" tại tòa ").append(criteria.building());
        }
        reason.append(".");

        String notice;
        // Gợi ý thay thế 1: Còn phòng cùng khung giờ nhưng không đủ thiết bị / khác tòa
        if (!baseAvailableWithoutEquipFilter.isEmpty()
                && (!criteria.equipment().isEmpty() || !criteria.building().isEmpty())) {
            baseAvailableWithoutEquipFilter.stream()
                    .limit(3)
                    .forEach(room -> alternativeCards.add(
                            toRoomCard(room, criteria.date(), criteria.startTime(), criteria.endTime(), defaultLeaderGroupId)));
            notice = "Gợi ý thay thế: Vẫn còn " + baseAvailableWithoutEquipFilter.size()
                    + " phòng trống cùng khung giờ (khác thiết bị hoặc tòa nhà). Bạn cũng có thể chỉnh tiêu chí bên dưới.";
            suggestions.add("Tìm phòng trống " + criteria.date().format(DATE_VN) + " từ "
                    + criteria.startTime().format(TIME_HM) + " đến " + criteria.endTime().format(TIME_HM));
        } else {
            // Gợi ý thay thế 2: Dò khung giờ lân cận (+2 giờ cùng ngày hoặc cùng giờ ngày hôm sau)
            LocalTime nextStart = criteria.startTime().plusHours(2);
            LocalTime nextEnd = criteria.endTime().plusHours(2);
            List<RoomDto> shiftedSameDay = (!nextEnd.isBefore(nextStart) && !nextEnd.isAfter(LocalTime.of(22, 0)))
                    ? filterRoomsByBuildingAndEquipment(
                            roomService.findAvailableRooms(
                                    LocalDateTime.of(criteria.date(), nextStart),
                                    LocalDateTime.of(criteria.date(), nextEnd),
                                    criteria.minCapacity()),
                            criteria)
                    : List.of();

            if (!shiftedSameDay.isEmpty()) {
                shiftedSameDay.stream()
                        .limit(3)
                        .forEach(room -> alternativeCards.add(
                                toRoomCard(room, criteria.date(), nextStart, nextEnd, defaultLeaderGroupId)));
                notice = "Gợi ý thay thế: Khung giờ kế tiếp " + nextStart.format(TIME_HM) + "–" + nextEnd.format(TIME_HM)
                        + " ngày " + criteria.date().format(DATE_VN) + " còn " + shiftedSameDay.size() + " phòng trống.";
                suggestions.add("Tìm phòng trống " + criteria.date().format(DATE_VN) + " từ "
                        + nextStart.format(TIME_HM) + " đến " + nextEnd.format(TIME_HM));
            } else {
                LocalDate nextDay = criteria.date().plusDays(1);
                List<RoomDto> nextDayRooms = filterRoomsByBuildingAndEquipment(
                        roomService.findAvailableRooms(
                                LocalDateTime.of(nextDay, criteria.startTime()),
                                LocalDateTime.of(nextDay, criteria.endTime()),
                                criteria.minCapacity()),
                        criteria);
                if (!nextDayRooms.isEmpty()) {
                    nextDayRooms.stream()
                            .limit(3)
                            .forEach(room -> alternativeCards.add(
                                    toRoomCard(room, nextDay, criteria.startTime(), criteria.endTime(), defaultLeaderGroupId)));
                    notice = "Gợi ý thay thế: Ngày hôm sau (" + nextDay.format(DATE_VN) + ") cùng khung giờ còn "
                            + nextDayRooms.size() + " phòng trống.";
                } else {
                    notice = "Không còn phòng trống ở các khung giờ lân cận. Hãy thử giảm yêu cầu sức chứa, bỏ bớt thiết bị hoặc chọn ngày khác bên dưới.";
                }
                suggestions.add("Ngày " + nextDay.format(DATE_VN) + " buổi sáng có phòng nào trống không?");
            }
        }

        List<AssistantActionDto> actions = isStaffRole()
                ? List.of(AssistantActionDto.secondary("Quản lý phòng học", "/manager/rooms"))
                : List.of(
                AssistantActionDto.primary("Xem toàn bộ lịch phòng", "/rooms"),
                AssistantActionDto.secondary("Gợi ý phòng tự động cho nhóm", "/insight")
        );

        return new AssistantStructuredResponseDto(
                AssistantIntent.ROOM_SEARCH,
                AssistantIntent.ROOM_SEARCH.getLabel(),
                AssistantOutcome.NO_DATA,
                reason.toString(),
                notice,
                false,
                false,
                LocalDateTime.now(),
                alternativeCards,
                actions,
                suggestions,
                extracted,
                List.of()
        );
    }

    // =========================================================================
    // 3. MY SCHEDULE (Grounding từ WeeklyScheduleService + Gemini RAG Tóm tắt)
    // =========================================================================

    private AssistantStructuredResponseDto handleMySchedule(Long userId, String originalQuestion) {
        if (isStaffRole()) {
            return new AssistantStructuredResponseDto(
                    AssistantIntent.MY_SCHEDULE,
                    AssistantIntent.MY_SCHEDULE.getLabel(),
                    AssistantOutcome.NO_DATA,
                    "Tài khoản Quản lý/Quản trị không có lịch học nhóm cá nhân như sinh viên.",
                    "Bạn có thể xem toàn bộ đơn đặt phòng và thống kê vận hành tại khu vực Quản lý.",
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(
                            AssistantActionDto.primary("Duyệt đơn đặt phòng", "/manager/bookings"),
                            AssistantActionDto.secondary("Xem Dashboard thống kê", "/manager/dashboard")
                    ),
                    List.of("Chiều mai từ 14h đến 16h còn phòng nào trống không?"),
                    Map.of(),
                    List.of()
            );
        }

        WeeklyScheduleDto schedule;
        try {
            schedule = weeklyScheduleService.getMiniWeeklySchedule(userId);
        } catch (AccessDeniedException ex) {
            return buildStudentOnlyNotice(AssistantIntent.MY_SCHEDULE,
                    "Bạn cần đăng nhập bằng tài khoản Sinh viên để xem lịch học nhóm cá nhân.");
        }

        List<AssistantCardDto> cards = new ArrayList<>();
        List<String> scheduleLines = new ArrayList<>();
        if (schedule != null && schedule.days() != null) {
            for (WeeklyDayScheduleDto day : schedule.days()) {
                if (day.items() == null || day.items().isEmpty()) {
                    continue;
                }
                for (WeeklyScheduleItemDto item : day.items()) {
                    String slot = day.dayLabel() + " (" + day.date().format(DATE_VN) + ") · "
                            + item.startTime().format(TIME_HM) + "–" + item.endTime().format(TIME_HM);
                    String subtitle = "Phòng " + item.roomCode() + " (Tòa " + item.building() + ")"
                            + (item.groupName() != null ? " · " + item.groupName() : "");
                    String meta = (item.purpose() != null && !item.purpose().isBlank())
                            ? "Nội dung: " + item.purpose()
                            : "Đơn #" + item.bookingId();
                    cards.add(new AssistantCardDto(
                            slot,
                            subtitle,
                            meta,
                            item.statusDisplayName(),
                            AssistantActionDto.secondary("Xem đơn", "/bookings")
                    ));
                    scheduleLines.add("- " + slot + " | " + subtitle + " | " + item.statusDisplayName() + " | " + meta);
                    if (cards.size() >= 6) {
                        break;
                    }
                }
                if (cards.size() >= 6) {
                    break;
                }
            }
        }

        if (cards.isEmpty()) {
            Page<GroupSummaryDto> myGroups = loadGroupsSafely(userId);
            String groupHint = myGroups.isEmpty()
                    ? "Bạn cũng chưa tham gia nhóm học tập nào."
                    : "Bạn hiện đang tham gia " + myGroups.getTotalElements() + " nhóm học tập.";
            return new AssistantStructuredResponseDto(
                    AssistantIntent.MY_SCHEDULE,
                    AssistantIntent.MY_SCHEDULE.getLabel(),
                    AssistantOutcome.NO_DATA,
                    "Tuần này (" + formatWeekRange(schedule) + ") bạn chưa có lịch đặt phòng học nhóm nào. " + groupHint,
                    "Hãy xem gợi ý phòng theo giờ rảnh chung của nhóm hoặc đặt phòng trực tiếp.",
                    false,
                    false,
                    LocalDateTime.now(),
                    List.of(),
                    List.of(
                            AssistantActionDto.primary("Đặt phòng học", "/bookings"),
                            AssistantActionDto.secondary("Gợi ý phòng cho nhóm", "/insight"),
                            AssistantActionDto.secondary("Nhóm học tập", "/groups")
                    ),
                    List.of("Chiều mai từ 14h đến 16h có phòng nào trống không?"),
                    Map.of(),
                    List.of()
            );
        }

        String defaultSummary = "Tuần này (" + formatWeekRange(schedule) + ") bạn có " + schedule.totalSessions()
                + " lịch đặt phòng học nhóm:";
        String finalAnswer = defaultSummary;
        boolean fallbackUsed = false;
        boolean rateLimited = false;

        String ragPrompt = "Bạn là trợ lý học tập StudyMate. Dựa CHÍNH XÁC vào danh sách lịch đặt phòng thật bên dưới "
                + "(KHÔNG bịa thêm buổi nào ngoài danh sách), hãy viết 2-3 câu ngắn gọn bằng tiếng Việt "
                + "tóm tắt lịch tuần này và nhắc sinh viên chuẩn bị cho buổi học gần nhất.\n"
                + "Câu hỏi sinh viên: " + originalQuestion + "\n"
                + "Lịch thật tuần " + formatWeekRange(schedule) + ":\n"
                + String.join("\n", scheduleLines);

        AssistantResponseDto ragRes = assistantService.runPrompt(
                userId,
                AiRequestType.STUDY_QA,
                "Tóm tắt lịch tuần: " + originalQuestion,
                ragPrompt,
                () -> defaultSummary
        );
        if (ragRes != null && ragRes.answer() != null && !ragRes.answer().isBlank()) {
            finalAnswer = ragRes.answer();
            fallbackUsed = ragRes.fallbackUsed();
            rateLimited = ragRes.rateLimited();
        }

        return new AssistantStructuredResponseDto(
                AssistantIntent.MY_SCHEDULE,
                AssistantIntent.MY_SCHEDULE.getLabel(),
                AssistantOutcome.SUCCESS,
                finalAnswer,
                "Dữ liệu được đồng bộ trực tiếp từ hệ thống đặt phòng của StudyMate.",
                fallbackUsed,
                rateLimited,
                LocalDateTime.now(),
                cards,
                List.of(
                        AssistantActionDto.primary("Mở lịch tuần chi tiết", "/insight"),
                        AssistantActionDto.secondary("Quản lý đặt phòng", "/bookings")
                ),
                List.of(),
                Map.of(),
                List.of()
        );
    }

    // =========================================================================
    // 4. PARTNER FIND (Grounding từ MatchingAiSearchService + MatchService)
    // =========================================================================

    private AssistantStructuredResponseDto handlePartnerFind(Long userId, String question, ProfileViewDto requester) {
        if (isStaffRole()) {
            return buildStudentOnlyNotice(AssistantIntent.PARTNER_FIND,
                    "Tính năng tìm bạn học phù hợp dành riêng cho tài khoản Sinh viên.");
        }

        List<String> faculties = academicCatalogService.getAllFacultyNames();
        AiMatchSearchPlan plan = matchingAiSearchService.interpretQuery(
                userId, question, faculties != null ? faculties : List.of());

        String faculty = plan != null && plan.faculty() != null ? plan.faculty().trim() : "";
        String subject = plan != null && plan.subject() != null ? plan.subject().trim() : "";

        // Case 1: Nếu hồ sơ sinh viên còn trống hoàn toàn và câu hỏi cũng không nêu khoa/môn rõ ràng
        boolean profileIncomplete = isProfileIncomplete(requester);
        if (profileIncomplete && faculty.isEmpty() && subject.isEmpty()) {
            return new AssistantStructuredResponseDto(
                    AssistantIntent.PARTNER_FIND,
                    AssistantIntent.PARTNER_FIND.getLabel(),
                    AssistantOutcome.NO_DATA,
                    "Hồ sơ học tập của bạn chưa khai báo môn học và khung giờ rảnh, đồng thời câu hỏi chưa nêu rõ khoa hoặc môn cần tìm.",
                    "Case 1 — Thiếu dữ liệu hồ sơ: Hãy cập nhật môn đang học & giờ rảnh để thuật toán ghép đôi chính xác nhất, hoặc nhập rõ Khoa/Môn ở khung bên dưới.",
                    plan != null && plan.usedFallback(),
                    plan != null && plan.rateLimited(),
                    LocalDateTime.now(),
                    List.of(),
                    List.of(
                            AssistantActionDto.primary("Cập nhật hồ sơ ngay", "/profile"),
                            AssistantActionDto.secondary("Mở trang Tìm bạn học", "/matching")
                    ),
                    List.of("Tìm bạn học môn OOP khoa Công nghệ thông tin"),
                    buildPartnerExtractedParams(faculty, subject),
                    List.of()
            );
        }

        return executePartnerSearch(userId, requester, faculty, subject, plan, false, question);
    }

    private AssistantStructuredResponseDto executePartnerSearch(Long userId,
                                                                ProfileViewDto requester,
                                                                String faculty,
                                                                String subject,
                                                                AiMatchSearchPlan plan,
                                                                boolean refinedByUser,
                                                                String originalQuestion) {
        Map<String, Object> extracted = buildPartnerExtractedParams(faculty, subject);
        List<ProfileViewDto> candidates = profileService.searchCandidateProfiles(userId, faculty, subject);
        boolean relaxed = false;

        // Nếu lọc kết hợp cả khoa & môn không ra ai -> nới lỏng bỏ khoa để gợi ý thay thế (Case 1)
        if (candidates.isEmpty() && !faculty.isEmpty() && !subject.isEmpty()) {
            candidates = profileService.searchCandidateProfiles(userId, "", subject);
            relaxed = !candidates.isEmpty();
        }

        if (candidates.isEmpty()) {
            StringBuilder msg = new StringBuilder("Không tìm thấy bạn học nào khớp điều kiện");
            if (!faculty.isEmpty()) {
                msg.append(" khoa \"").append(faculty).append("\"");
            }
            if (!subject.isEmpty()) {
                msg.append(" môn \"").append(subject).append("\"");
            }
            msg.append(".");

            return new AssistantStructuredResponseDto(
                    AssistantIntent.PARTNER_FIND,
                    AssistantIntent.PARTNER_FIND.getLabel(),
                    AssistantOutcome.NO_DATA,
                    msg.toString(),
                    "Gợi ý: Hãy thử xóa bớt bộ lọc Khoa hoặc dùng tên/mã môn ngắn hơn ngay trong khung chỉnh sửa bên dưới.",
                    plan != null && plan.usedFallback(),
                    plan != null && plan.rateLimited(),
                    LocalDateTime.now(),
                    List.of(),
                    List.of(
                            AssistantActionDto.primary("Mở trang Tìm bạn học", "/matching"),
                            AssistantActionDto.secondary("Cập nhật hồ sơ của bạn", "/profile")
                    ),
                    List.of("Tìm bạn học chung môn với hồ sơ của mình"),
                    extracted,
                    List.of()
            );
        }

        ProfileViewDto safeRequester = requester != null ? requester : loadProfileSafely(userId);
        List<MatchResultDto> topMatches = candidates.stream()
                .map(candidate -> {
                    MatchResultDto match = matchService.calculateMatch(safeRequester, candidate);
                    int bonus = matchingAiSearchService.calculateRelevanceBonus(candidate, plan);
                    return new ScoredMatch(match, bonus);
                })
                .sorted(Comparator.comparingInt((ScoredMatch sm) -> sm.match().score() + sm.bonus()).reversed()
                        .thenComparing(Comparator.comparingInt((ScoredMatch sm) -> sm.match().score()).reversed())
                        .thenComparing(sm -> sm.match().fullName()))
                .limit(3)
                .map(ScoredMatch::match)
                .toList();

        List<AssistantCardDto> cards = topMatches.stream()
                .map(match -> {
                    String sub = joinNonBlank(" · ", match.faculty(), match.className(), match.studyGoalLabel());
                    String subjectsMeta = match.subjects() != null && !match.subjects().isEmpty()
                            ? "Môn: " + String.join(", ", match.subjects().stream().limit(3).toList())
                            : "Chưa cập nhật danh sách môn";
                    return new AssistantCardDto(
                            match.fullName(),
                            sub.isEmpty() ? "Sinh viên StudyMate" : sub,
                            subjectsMeta,
                            match.score() + "/100",
                            AssistantActionDto.primary("Xem hồ sơ", "/matching/" + match.candidateUserId())
                    );
                })
                .toList();

        StringBuilder fallbackAnswer = new StringBuilder();
        if (relaxed) {
            fallbackAnswer.append("Không có bạn học khớp đồng thời cả khoa và môn đã chọn; mình mở rộng sang toàn trường và tìm thấy ")
                    .append(candidates.size()).append(" ứng viên phù hợp môn \"").append(subject).append("\":");
        } else {
            fallbackAnswer.append(refinedByUser ? "Kết quả sau khi chỉnh bộ lọc: tìm thấy " : "Tìm thấy ")
                    .append(candidates.size())
                    .append(" bạn học phù hợp. Top ").append(cards.size()).append(" gợi ý cao điểm nhất:");
        }

        // RAG Tư vấn bạn học từ đúng Top 3 ứng viên thật (và tránh lỗi gắn nhầm fallbackUsed khi câu không nêu khoa/môn)
        String finalAnswer = fallbackAnswer.toString();
        boolean fallbackUsed = false;
        boolean rateLimited = plan != null && plan.rateLimited();
        if (!refinedByUser && originalQuestion != null && !originalQuestion.isBlank()) {
            String ragPrompt = buildPartnerRagPrompt(originalQuestion, topMatches, candidates.size());
            AssistantResponseDto ragRes = assistantService.runPrompt(
                    userId,
                    AiRequestType.STUDY_QA,
                    "Tư vấn bạn học: " + originalQuestion,
                    ragPrompt,
                    fallbackAnswer::toString
            );
            if (ragRes != null && ragRes.answer() != null && !ragRes.answer().isBlank()) {
                finalAnswer = ragRes.answer();
                fallbackUsed = ragRes.fallbackUsed();
                rateLimited = ragRes.rateLimited();
            }
        }

        String notice = isProfileIncomplete(safeRequester)
                ? "Mẹo: Hồ sơ bạn còn thiếu môn học hoặc giờ rảnh — cập nhật để điểm phù hợp chính xác hơn. Bạn cũng có thể sửa Khoa/Môn bên dưới."
                : "Nếu AI hiểu chưa đúng Khoa hoặc Môn học, bạn có thể sửa trực tiếp bên dưới và bấm Tìm lại.";

        String matchingUrl = UriComponentsBuilder.fromPath("/matching")
                .queryParamIfPresent("faculty", faculty.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(faculty))
                .queryParamIfPresent("subject", subject.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(subject))
                .build()
                .encode()
                .toUriString();

        List<AssistantActionDto> actions = new ArrayList<>();
        actions.add(AssistantActionDto.secondary("Xem đầy đủ trên trang Matching", matchingUrl));
        if (isProfileIncomplete(safeRequester)) {
            actions.add(AssistantActionDto.secondary("Cập nhật hồ sơ", "/profile"));
        }

        return new AssistantStructuredResponseDto(
                AssistantIntent.PARTNER_FIND,
                AssistantIntent.PARTNER_FIND.getLabel(),
                relaxed ? AssistantOutcome.NO_DATA : AssistantOutcome.SUCCESS,
                finalAnswer,
                notice,
                fallbackUsed,
                rateLimited,
                LocalDateTime.now(),
                cards,
                actions,
                List.of(),
                extracted,
                List.of()
        );
    }

    // =========================================================================
    // 5. CHECKLIST TỪ CHẾ ĐỘ HỎI ĐÁP & STUDY PLAN CÓ NGỮ CẢNH HỒ SƠ
    // =========================================================================

    private AssistantStructuredResponseDto handleChecklistFromAsk(Long userId, String question) {
        List<String> lines = java.util.Arrays.stream(question.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (lines.size() >= 2) {
            return summarizeChecklist(userId, "Nhóm học", lines);
        }
        return new AssistantStructuredResponseDto(
                AssistantIntent.GROUP_CHECKLIST,
                AssistantIntent.GROUP_CHECKLIST.getLabel(),
                AssistantOutcome.NO_DATA,
                "Để tóm tắt thảo luận thành checklist, bạn hãy chuyển sang tab \"Tóm tắt chat thành checklist\" và dán các dòng trao đổi của nhóm (mỗi dòng 1 ý).",
                "Sau khi AI tóm tắt, bạn có thể sửa chữ, thêm hoặc xóa từng đầu việc trước khi gửi vào nhóm.",
                false,
                false,
                LocalDateTime.now(),
                List.of(),
                List.of(AssistantActionDto.secondary("Mở Chat nhóm", "/chat")),
                List.of(),
                Map.of(),
                List.of()
        );
    }

    private AssistantStructuredResponseDto handleStudyPlan(Long userId, String question, ProfileViewDto profile) {
        String contextBlock = buildProfileContextBlock(profile);
        String prompt = "Bạn là trợ lý học tập StudyMate cho sinh viên đại học Việt Nam.\n"
                + "QUY TẮC BẮT BUỘC:\n"
                + "- CHỈ trả lời nội dung học tập, ôn thi, lập lộ trình học nhóm và phân công nhiệm vụ.\n"
                + "- Dựa vào ngữ cảnh hồ sơ sinh viên (nếu có) để gợi ý sát thực tế.\n"
                + "- Trình bày ngắn gọn, rõ từng mốc thời gian hoặc gạch đầu dòng bằng tiếng Việt.\n"
                + contextBlock
                + "\nYêu cầu của sinh viên: " + question;

        AssistantResponseDto llmResponse = assistantService.runPrompt(
                userId,
                AiRequestType.STUDY_QA,
                question,
                prompt,
                () -> buildStudyPlanFallback(question, profile)
        );

        String notice = llmResponse.rateLimited()
                ? "Bạn đã dùng hết lượt AI trong giờ — đang hiển thị lộ trình dự phòng."
                : (llmResponse.fallbackUsed()
                ? "Đang sử dụng lộ trình gợi ý dự phòng dựa trên hồ sơ của bạn."
                : "Lộ trình được cá nhân hóa theo ngữ cảnh hồ sơ StudyMate của bạn.");

        List<AssistantActionDto> actions = isStaffRole()
                ? List.of()
                : List.of(
                AssistantActionDto.secondary("Tạo / mở Nhóm học", "/groups"),
                AssistantActionDto.secondary("Đặt phòng ôn tập", "/bookings")
        );

        return new AssistantStructuredResponseDto(
                AssistantIntent.STUDY_PLAN,
                AssistantIntent.STUDY_PLAN.getLabel(),
                llmResponse.fallbackUsed() ? AssistantOutcome.FALLBACK : AssistantOutcome.SUCCESS,
                llmResponse.answer(),
                notice,
                llmResponse.fallbackUsed(),
                llmResponse.rateLimited(),
                llmResponse.createdAt(),
                List.of(),
                actions,
                List.of(),
                Map.of(),
                List.of()
        );
    }

    // =========================================================================
    // Helper methods (Hybrid Guardrail & RAG Prompts)
    // =========================================================================

    private AssistantIntent classifyAmbiguousWithLlm(Long userId, String question) {
        String prompt = "Bạn là bộ phân loại ý định cho hệ thống StudyMate (ghép nhóm học tập và đặt phòng học đại học).\n"
                + "CHỈ trả về ĐÚNG 1 nhãn trong 6 nhãn sau (không giải thích thêm):\n"
                + "- ROOM_SEARCH: hỏi phòng trống, đặt phòng, tìm chỗ học có thiết bị/sức chứa\n"
                + "- MY_SCHEDULE: hỏi lịch học nhóm, lịch đặt phòng tuần này của bản thân\n"
                + "- PARTNER_FIND: hỏi tìm bạn học, ghép đôi, tìm thành viên nhóm\n"
                + "- GROUP_CHECKLIST: muốn tóm tắt trao đổi nhóm thành checklist công việc\n"
                + "- STUDY_PLAN: hỏi cách học, ôn thi, làm đồ án, chia việc học nhóm, phương pháp học đại học\n"
                + "- OUT_OF_SCOPE: mọi câu hỏi ngoài phạm vi học tập đại học và StudyMate\n"
                + "Câu người dùng: " + question;
        String raw = assistantService.tryCallLlmIfAllowed(userId, prompt);
        if (raw == null || raw.isBlank()) {
            return AssistantIntent.OUT_OF_SCOPE;
        }
        String upper = raw.trim().toUpperCase(java.util.Locale.ROOT);
        for (AssistantIntent candidate : AssistantIntent.values()) {
            if (upper.contains(candidate.name())) {
                return candidate;
            }
        }
        return AssistantIntent.OUT_OF_SCOPE;
    }

    private String buildRoomExtractionPrompt(String question, LocalDate today) {
        return "Bạn là bộ trích xuất tham số tìm phòng học trên StudyMate.\n"
                + "Hôm nay là " + today.format(DATE_ISO) + " (" + today.getDayOfWeek() + ").\n"
                + "Hãy trích xuất từ câu sau và CHỈ trả về JSON hợp lệ (không giải thích thêm):\n"
                + "{\"date\":\"YYYY-MM-DD hoặc rỗng\","
                + "\"startTime\":\"HH:mm hoặc rỗng\","
                + "\"endTime\":\"HH:mm hoặc rỗng\","
                + "\"minCapacity\":số_nguyên_hoặc_0,"
                + "\"equipment\":\"danh sách thiết bị ngăn cách dấu phẩy hoặc rỗng\","
                + "\"building\":\"mã tòa nhà như A1, B1 hoặc rỗng\"}\n"
                + "Câu hỏi: " + question;
    }

    private String buildRoomRagPrompt(String originalQuestion,
                                      AssistantIntentRouter.RoomSearchCriteria criteria,
                                      List<RoomDto> topRooms,
                                      int totalMatched) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là trợ lý StudyMate. Dựa CHÍNH XÁC vào danh sách phòng trống thật dưới đây ")
                .append("(KHÔNG được bịa thêm phòng hay thiết bị nào ngoài danh sách), ")
                .append("hãy viết 2-3 câu ngắn gọn, thân thiện bằng tiếng Việt tư vấn cho sinh viên nên chọn phòng nào phù hợp nhất.\n")
                .append("Câu hỏi sinh viên: ").append(originalQuestion).append("\n")
                .append("Khung giờ: ").append(formatSlot(criteria.date(), criteria.startTime(), criteria.endTime()))
                .append(" (tổng cộng ").append(totalMatched).append(" phòng trống).\n")
                .append("Danh sách phòng thật từ hệ thống:\n");
        for (RoomDto room : topRooms) {
            sb.append("- Phòng ").append(room.code())
                    .append(" (Tòa ").append(room.building()).append(")")
                    .append(", sức chứa ").append(room.capacity()).append(" chỗ")
                    .append(", thiết bị: ")
                    .append(room.equipment() != null && !room.equipment().isBlank() ? room.equipment() : "cơ bản")
                    .append("\n");
        }
        return sb.toString();
    }

    private String buildPartnerRagPrompt(String originalQuestion,
                                         List<MatchResultDto> topMatches,
                                         int totalCandidates) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là trợ lý StudyMate. Dựa CHÍNH XÁC vào danh sách ứng viên thật dưới đây ")
                .append("(KHÔNG bịa thêm tên hay thông tin ngoài danh sách), ")
                .append("hãy viết 2-3 câu ngắn gọn bằng tiếng Việt tư vấn sinh viên nên kết nối với bạn nào trước.\n")
                .append("Câu hỏi sinh viên: ").append(originalQuestion).append("\n")
                .append("Tổng ứng viên khớp bộ lọc: ").append(totalCandidates).append(". Top gợi ý thật:\n");
        for (MatchResultDto match : topMatches) {
            sb.append("- ").append(match.fullName())
                    .append(" | Điểm phù hợp: ").append(match.score()).append("/100")
                    .append(" | Khoa: ").append(match.faculty() != null ? match.faculty() : "chưa rõ");
            if (match.studyGoalLabel() != null) {
                sb.append(" | Mục tiêu: ").append(match.studyGoalLabel());
            }
            if (match.subjects() != null && !match.subjects().isEmpty()) {
                sb.append(" | Môn: ").append(String.join(", ", match.subjects().stream().limit(3).toList()));
            }
            if (match.availabilitySlots() != null && !match.availabilitySlots().isEmpty()) {
                sb.append(" | Giờ rảnh: ").append(String.join(", ", match.availabilitySlots().stream().limit(3).toList()));
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private List<RoomDto> filterRoomsByBuildingAndEquipment(List<RoomDto> rooms,
                                                            AssistantIntentRouter.RoomSearchCriteria criteria) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<String> equipTokens = criteria.equipmentTokens();
        String buildingFilter = intentRouter.normalize(criteria.building());

        return rooms.stream()
                .filter(room -> {
                    if (!buildingFilter.isEmpty()) {
                        String normBuilding = intentRouter.normalize(room.building());
                        if (!normBuilding.contains(buildingFilter)) {
                            return false;
                        }
                    }
                    if (!equipTokens.isEmpty()) {
                        String normEquip = intentRouter.normalize(room.equipment());
                        for (String token : equipTokens) {
                            if (!normEquip.contains(intentRouter.normalize(token))) {
                                return false;
                            }
                        }
                    }
                    return true;
                })
                .toList();
    }

    private AssistantCardDto toRoomCard(RoomDto room,
                                        LocalDate date,
                                        LocalTime startTime,
                                        LocalTime endTime,
                                        Long defaultGroupId) {
        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromPath("/bookings")
                .queryParam("roomId", room.id())
                .queryParam("date", date.format(DATE_ISO))
                .queryParam("startTime", startTime.format(TIME_HM))
                .queryParam("endTime", endTime.format(TIME_HM));
        if (defaultGroupId != null) {
            uriBuilder.queryParam("groupId", defaultGroupId);
        }

        String equipText = (room.equipment() != null && !room.equipment().isBlank())
                ? "Thiết bị: " + room.equipment()
                : "Thiết bị cơ bản";
        AssistantActionDto action = isStaffRole()
                ? AssistantActionDto.secondary("Xem phòng", "/manager/rooms")
                : AssistantActionDto.primary("Đặt phòng này", uriBuilder.build().toUriString());

        return new AssistantCardDto(
                room.code() + " · Tòa " + room.building(),
                "Trống " + date.format(DATE_VN) + " (" + startTime.format(TIME_HM) + "–" + endTime.format(TIME_HM) + ")",
                equipText,
                room.capacity() + " chỗ",
                action
        );
    }

    private Map<String, Object> buildRoomExtractedParams(AssistantIntentRouter.RoomSearchCriteria criteria) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("date", criteria.date().format(DATE_ISO));
        params.put("startTime", criteria.startTime().format(TIME_HM));
        params.put("endTime", criteria.endTime().format(TIME_HM));
        params.put("minCapacity", criteria.minCapacity() != null ? criteria.minCapacity() : "");
        params.put("equipment", criteria.equipment() != null ? criteria.equipment() : "");
        params.put("building", criteria.building() != null ? criteria.building() : "");
        return params;
    }

    private Map<String, Object> buildPartnerExtractedParams(String faculty, String subject) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("faculty", faculty != null ? faculty : "");
        params.put("subject", subject != null ? subject : "");
        return params;
    }

    private AssistantStructuredResponseDto buildStudentOnlyNotice(AssistantIntent intent, String message) {
        return new AssistantStructuredResponseDto(
                intent,
                intent.getLabel(),
                AssistantOutcome.NO_DATA,
                message,
                "Tài khoản Quản lý/Quản trị vẫn có thể tra cứu phòng trống hoặc lập kế hoạch/checklist.",
                false,
                false,
                LocalDateTime.now(),
                List.of(),
                List.of(AssistantActionDto.secondary("Quản lý phòng học", "/manager/rooms")),
                List.of("Chiều mai từ 14h đến 16h còn phòng nào trống không?"),
                Map.of(),
                List.of()
        );
    }

    private ProfileViewDto loadProfileSafely(Long userId) {
        if (userId == null) {
            return null;
        }
        try {
            return profileService.getProfileForUser(userId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private Page<GroupSummaryDto> loadGroupsSafely(Long userId) {
        try {
            Page<GroupSummaryDto> groups = groupService.getMyGroups(userId, PageRequest.of(0, 10));
            return groups != null ? groups : Page.empty();
        } catch (RuntimeException ex) {
            return Page.empty();
        }
    }

    private Long findFirstLeaderGroupId(Long userId) {
        if (isStaffRole()) {
            return null;
        }
        return loadGroupsSafely(userId).getContent().stream()
                .filter(g -> g != null && Objects.equals(userId, g.leaderId()))
                .map(GroupSummaryDto::id)
                .findFirst()
                .orElse(null);
    }

    private boolean isProfileIncomplete(ProfileViewDto profile) {
        if (profile == null) {
            return true;
        }
        boolean noSubjects = profile.subjects() == null || profile.subjects().isEmpty();
        boolean noSlots = profile.availabilitySlots() == null || profile.availabilitySlots().isEmpty();
        return noSubjects && noSlots;
    }

    private List<String> extractSubjectLabels(ProfileViewDto profile) {
        if (profile == null || profile.subjects() == null) {
            return List.of();
        }
        List<String> labels = new ArrayList<>();
        for (SubjectDto sub : profile.subjects()) {
            if (sub == null) {
                continue;
            }
            if (sub.getSubjectCode() != null && !sub.getSubjectCode().isBlank()) {
                labels.add(sub.getSubjectCode().trim());
            }
            if (sub.getSubjectName() != null && !sub.getSubjectName().isBlank()) {
                labels.add(sub.getSubjectName().trim());
            }
        }
        return labels;
    }

    private String buildProfileContextBlock(ProfileViewDto profile) {
        if (profile == null) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        if (profile.faculty() != null && !profile.faculty().isBlank()) {
            lines.add("- Khoa: " + profile.faculty());
        }
        if (profile.academicLevel() != null) {
            lines.add("- Trình độ: " + profile.academicLevel().getLabel());
        }
        if (profile.studyGoal() != null) {
            lines.add("- Mục tiêu học: " + profile.studyGoal().getLabel());
        }
        List<String> subjects = extractSubjectLabels(profile);
        if (!subjects.isEmpty()) {
            lines.add("- Môn đang học: " + String.join(", ", subjects.stream().limit(6).toList()));
        }
        if (lines.isEmpty()) {
            return "";
        }
        return "Ngữ cảnh hồ sơ sinh viên:\n" + String.join("\n", lines);
    }

    private String buildStudyPlanFallback(String question, ProfileViewDto profile) {
        String subjectHint = "";
        if (profile != null && profile.subjects() != null && !profile.subjects().isEmpty()) {
            SubjectDto first = profile.subjects().get(0);
            String name = first.getSubjectName() != null ? first.getSubjectName() : first.getSubjectCode();
            if (name != null && !name.isBlank()) {
                subjectHint = " (liên kết môn " + name + " trong hồ sơ của bạn)";
            }
        }
        return "Lộ trình gợi ý (chế độ dự phòng)" + subjectHint + ":\n"
                + "• 0–20 phút: Thống nhất mục tiêu cho \"" + question + "\" và liệt kê 3 phần kiến thức trọng tâm.\n"
                + "• 20–80 phút: Chia cặp làm bài tập/code thực hành trực tiếp và rà lỗi chéo.\n"
                + "• 80–110 phút: Tổng hợp câu hỏi khó, chữa bài chung trên bảng trắng.\n"
                + "• 110–120 phút: Chốt checklist việc về nhà và đặt lịch buổi tiếp theo trên StudyMate.";
    }

    private boolean isStaffRole() {
        return SecurityUtils.getCurrentRole()
                .map(role -> role == Role.MANAGER || role == Role.ADMIN)
                .orElse(false);
    }

    private String formatSlot(LocalDate date, LocalTime start, LocalTime end) {
        return date.format(DATE_VN) + " (" + start.format(TIME_HM) + "–" + end.format(TIME_HM) + ")";
    }

    private String formatWeekRange(WeeklyScheduleDto schedule) {
        if (schedule == null || schedule.weekStart() == null || schedule.weekEnd() == null) {
            return "tuần hiện tại";
        }
        return schedule.weekStart().format(DATE_VN) + " – " + schedule.weekEnd().format(DATE_VN);
    }

    private String joinNonBlank(String delimiter, String... parts) {
        List<String> valid = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                valid.add(p.trim());
            }
        }
        return String.join(delimiter, valid);
    }

    private record ScoredMatch(MatchResultDto match, int bonus) {
    }
}
