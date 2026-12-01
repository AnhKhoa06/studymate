package com.studymate.room.controller;

import com.studymate.room.dto.ScheduleImportResultDto;
import com.studymate.room.service.RoomClassScheduleService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/manager/room-schedules")
@PreAuthorize("hasRole('MANAGER')")
public class ManagerRoomScheduleController {

    private static final int PAGE_SIZE = 20;

    private final RoomClassScheduleService scheduleService;

    public ManagerRoomScheduleController(RoomClassScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public String view(@RequestParam(name = "q", required = false) String keyword,
                       @RequestParam(name = "page", defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("schedulesPage",
                scheduleService.search(keyword, PageRequest.of(Math.max(0, page), PAGE_SIZE)));
        model.addAttribute("keyword", keyword != null ? keyword.trim() : "");
        return "manager/room-schedules";
    }

    @PostMapping("/import")
    public String importCsv(@RequestParam("file") MultipartFile file, RedirectAttributes redirectAttributes) {
        try {
            ScheduleImportResultDto result = scheduleService.importCsv(file);
            redirectAttributes.addFlashAttribute("importResult", result);
            if (result.applied()) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã thay thế lịch học bằng " + result.imported() + " dòng từ file.");
            } else {
                redirectAttributes.addFlashAttribute("errorMessage",
                        "File có lỗi nên chưa áp dụng. Lịch học cũ được giữ nguyên.");
            }
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/manager/room-schedules";
    }

    @GetMapping("/sample.csv")
    public ResponseEntity<byte[]> downloadSample() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"room_schedule_sample.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(scheduleService.generateSampleCsv());
    }
}