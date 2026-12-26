package com.studymate.room.controller;

import com.studymate.common.security.SecurityUtils;
import com.studymate.room.dto.RoomBlockFormRequest;
import com.studymate.room.service.RoomBlockService;
import com.studymate.room.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/manager/room-blocks")
@PreAuthorize("hasRole('MANAGER')")
public class ManagerRoomBlockController {

    private static final int PAGE_SIZE = 10;

    private final RoomBlockService blockService;
    private final RoomService roomService;

    public ManagerRoomBlockController(RoomBlockService blockService, RoomService roomService) {
        this.blockService = blockService;
        this.roomService = roomService;
    }

    @GetMapping
    public String view(@RequestParam(name = "roomId", required = false) Long roomId,
                       @RequestParam(name = "reason", required = false) String reason,
                       @RequestParam(name = "page", defaultValue = "0") int page,
                       Model model) {
        if (!model.containsAttribute("blockForm")) {
            RoomBlockFormRequest form = new RoomBlockFormRequest();
            form.setRoomId(roomId);
            if (reason != null && !reason.isBlank()) {
                form.setReason(reason.trim());
            }
            model.addAttribute("blockForm", form);
        }
        populateModel(model, page);
        return "manager/room-blocks";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("blockForm") RoomBlockFormRequest form,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (!bindingResult.hasErrors()) {
            try {
                blockService.createBlock(requireCurrentUserId(), form);
                redirectAttributes.addFlashAttribute("successMessage", "Đã khóa phòng trong khung giờ đã chọn.");
                return "redirect:/manager/room-blocks";
            } catch (IllegalArgumentException | IllegalStateException | RoomService.RoomNotFoundException ex) {
                bindingResult.reject("block.error", ex.getMessage());
            }
        }
        populateModel(model, 0);
        return "manager/room-blocks";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            blockService.deleteBlock(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã mở khóa khung giờ.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/manager/room-blocks";
    }

    private void populateModel(Model model, int page) {
        model.addAttribute("blocksPage", blockService.listUpcoming(PageRequest.of(Math.max(0, page), PAGE_SIZE)));
        model.addAttribute("rooms", roomService.listAvailableRoomsForSelection());
    }

    private Long requireCurrentUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Chưa đăng nhập"));
    }
}