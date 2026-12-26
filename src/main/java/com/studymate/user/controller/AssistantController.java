package com.studymate.user.controller;

import com.studymate.common.security.SecurityUtils;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.AssistantStructuredResponseDto;
import com.studymate.user.service.AssistantService;
import com.studymate.user.service.StudyAssistantOrchestrator;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/assistant")
public class AssistantController {

    private final AssistantService assistantService;
    private final StudyAssistantOrchestrator orchestrator;

    public AssistantController(AssistantService assistantService,
                               StudyAssistantOrchestrator orchestrator) {
        this.assistantService = assistantService;
        this.orchestrator = orchestrator;
    }

    @GetMapping
    public String viewAssistant(Model model) {
        Long userId = requireCurrentUserId();
        model.addAttribute("history", assistantService.getRecentHistory(userId));
        return "user/assistant";
    }

    @PostMapping("/api/ask")
    @ResponseBody
    public ResponseEntity<?> askAssistantApi(@RequestParam("question") String question) {
        Long userId = requireCurrentUserId();
        try {
            AssistantStructuredResponseDto response = orchestrator.ask(userId, question);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api/checklist")
    @ResponseBody
    public ResponseEntity<?> summarizeChecklistApi(
            @RequestParam(name = "groupName", defaultValue = "Nhóm học") String groupName,
            @RequestParam("chatContent") String chatContent) {
        Long userId = requireCurrentUserId();
        List<String> lines = splitLines(chatContent);
        try {
            AssistantStructuredResponseDto response = orchestrator.summarizeChecklist(userId, groupName, lines);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api/refine-rooms")
    @ResponseBody
    public ResponseEntity<?> refineRoomSearchApi(
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam("startTime") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
            @RequestParam("endTime") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
            @RequestParam(name = "minCapacity", required = false) Integer minCapacity,
            @RequestParam(name = "equipment", required = false, defaultValue = "") String equipment,
            @RequestParam(name = "building", required = false, defaultValue = "") String building) {
        Long userId = requireCurrentUserId();
        try {
            AssistantStructuredResponseDto response = orchestrator.refineRoomSearch(
                    userId, date, startTime, endTime, minCapacity, equipment, building);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api/refine-partners")
    @ResponseBody
    public ResponseEntity<?> refinePartnerSearchApi(
            @RequestParam(name = "faculty", required = false, defaultValue = "") String faculty,
            @RequestParam(name = "subject", required = false, defaultValue = "") String subject) {
        Long userId = requireCurrentUserId();
        try {
            AssistantStructuredResponseDto response = orchestrator.refinePartnerSearch(userId, faculty, subject);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/ask")
    public String askAssistant(@RequestParam("question") String question,
                               RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        try {
            AssistantResponseDto response = assistantService.askStudyAssistant(userId, question);
            redirectAttributes.addFlashAttribute("latestUserPrompt", question != null ? question.trim() : "");
            redirectAttributes.addFlashAttribute("latestResponse", response);
            if (response.rateLimited()) {
                redirectAttributes.addFlashAttribute("infoMessage", "Bạn đã dùng hết lượt AI trong giờ, đang hiển thị gợi ý dự phòng.");
            }
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/assistant";
    }

    @PostMapping("/checklist")
    public String summarizeChecklist(@RequestParam(name = "groupName", defaultValue = "Nhóm học") String groupName,
                                     @RequestParam("chatContent") String chatContent,
                                     RedirectAttributes redirectAttributes) {
        Long userId = requireCurrentUserId();
        List<String> lines = splitLines(chatContent);
        try {
            AssistantResponseDto response = assistantService.summarizeChatToChecklist(userId, groupName, lines);
            String promptDisplay = (groupName != null && !groupName.isBlank())
                    ? "[" + groupName.trim() + "]\n" + String.join("\n", lines)
                    : String.join("\n", lines);
            redirectAttributes.addFlashAttribute("latestUserPrompt", promptDisplay);
            redirectAttributes.addFlashAttribute("latestResponse", response);
            if (response.rateLimited()) {
                redirectAttributes.addFlashAttribute("infoMessage", "Bạn đã dùng hết lượt AI trong giờ, đang hiển thị checklist dự phòng.");
            }
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/assistant";
    }

    private List<String> splitLines(String chatContent) {
        if (chatContent == null) {
            return List.of();
        }
        return Arrays.stream(chatContent.split("\\r?\\n"))
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .toList();
    }

    private Long requireCurrentUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Chưa đăng nhập"));
    }
}
