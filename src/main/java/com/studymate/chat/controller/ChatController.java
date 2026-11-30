package com.studymate.chat.controller;

import com.studymate.chat.dto.ChatEventDto;
import com.studymate.chat.dto.ChatMessageDto;
import com.studymate.chat.dto.ChatSendRequest;
import com.studymate.chat.service.ChatService;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupDetailDto;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Controller
@RequestMapping("/chat")
@PreAuthorize("hasRole('STUDENT')")
public class ChatController {

    private static final int MESSAGE_PAGE_SIZE = 200;
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[a-zA-Z0-9._-]+$");
    private static final Map<String, String> ALLOWED_IMAGE_TYPES = Map.of(
            "image/png", ".png",
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/webp", ".webp",
            "image/gif", ".gif"
    );

    private final ChatService chatService;
    private final GroupService groupService;
    private final SimpMessagingTemplate messagingTemplate;
    private final Path uploadDir;

    public ChatController(ChatService chatService,
                          GroupService groupService,
                          SimpMessagingTemplate messagingTemplate,
                          @Value("${app.chat.upload-dir:uploads/chat}") String uploadDirPath) {
        this.chatService = chatService;
        this.groupService = groupService;
        this.messagingTemplate = messagingTemplate;
        this.uploadDir = Paths.get(uploadDirPath).toAbsolutePath().normalize();
    }

    @GetMapping
    public String viewChat(@AuthenticationPrincipal CurrentUser currentUser,
                           @RequestParam(name = "groupId", required = false) Long groupId,
                           @RequestParam(name = "page", defaultValue = "0") int page,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        Long userId = currentUser.getId();
        List<GroupSummaryDto> myGroups = groupService.getMyGroups(userId, PageRequest.of(0, 50)).getContent();
        model.addAttribute("myGroups", myGroups);
        model.addAttribute("currentUserId", userId);

        Long activeGroupId = groupId;
        if (activeGroupId == null && !myGroups.isEmpty()) {
            activeGroupId = myGroups.getFirst().id();
        }

        if (activeGroupId != null) {
            try {
                GroupDetailDto activeGroup = groupService.getGroupDetail(activeGroupId, userId);
                Page<ChatMessageDto> historyPage = chatService.getHistory(
                        activeGroupId, userId, PageRequest.of(Math.max(0, page), MESSAGE_PAGE_SIZE));

                // Dao nguoc thu tu trong trang hien tai de tin nhan cu o tren, tin nhan moi o duoi
                List<ChatMessageDto> chronologicalMessages = new ArrayList<>(historyPage.getContent());
                Collections.reverse(chronologicalMessages);

                model.addAttribute("activeGroup", activeGroup);
                model.addAttribute("historyPage", historyPage);
                model.addAttribute("messages", chronologicalMessages);
            } catch (GroupService.GroupNotFoundException ex) {
                redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
                return "redirect:/chat";
            }
        }

        if (!model.containsAttribute("messageForm")) {
            model.addAttribute("messageForm", new ChatSendRequest());
        }
        return "chat/index";
    }

    @PostMapping("/{groupId}/messages")
    public String sendMessageHttp(@PathVariable("groupId") Long groupId,
                                  @AuthenticationPrincipal CurrentUser currentUser,
                                  @Valid @ModelAttribute("messageForm") ChatSendRequest form,
                                  BindingResult bindingResult,
                                  RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Nội dung tin nhắn không hợp lệ.");
            redirectAttributes.addAttribute("groupId", groupId);
            return "redirect:/chat";
        }
        ChatMessageDto saved = chatService.sendMessage(groupId, currentUser.getId(), form.getContent(), form.getReplyToId());
        messagingTemplate.convertAndSend("/topic/groups/" + groupId, saved);
        redirectAttributes.addAttribute("groupId", groupId);
        return "redirect:/chat";
    }

    @PostMapping("/{groupId}/images")
    @ResponseBody
    public ResponseEntity<?> uploadImage(@PathVariable("groupId") Long groupId,
                                         @AuthenticationPrincipal CurrentUser currentUser,
                                         @RequestParam("image") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng chọn một tệp ảnh."));
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            return ResponseEntity.badRequest().body(Map.of("message", "Ảnh vượt quá dung lượng tối đa 10MB."));
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        String ext = ALLOWED_IMAGE_TYPES.get(contentType);
        if (ext == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Chỉ hỗ trợ ảnh PNG, JPG, WEBP hoặc GIF."));
        }

        try {
            Files.createDirectories(uploadDir);
            String fileName = UUID.randomUUID() + ext;
            Path target = uploadDir.resolve(fileName).normalize();
            if (!target.startsWith(uploadDir)) {
                return ResponseEntity.badRequest().body(Map.of("message", "Tên tệp không hợp lệ."));
            }
            file.transferTo(target);

            ChatMessageDto saved = chatService.sendImageMessage(groupId, currentUser.getId(), "/chat/images/" + fileName);
            messagingTemplate.convertAndSend("/topic/groups/" + groupId, saved);
            return ResponseEntity.ok(saved);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        } catch (IOException ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Không thể lưu ảnh lúc này. Vui lòng thử lại."));
        }
    }

    @GetMapping("/images/{fileName:.+}")
    @ResponseBody
    public ResponseEntity<Resource> serveImage(@PathVariable("fileName") String fileName,
                                               @RequestParam(name = "download", defaultValue = "false") boolean download) {
        if (fileName == null || !SAFE_FILENAME.matcher(fileName).matches() || fileName.contains("..")) {
            return ResponseEntity.badRequest().build();
        }
        Path target = uploadDir.resolve(fileName).normalize();
        if (!target.startsWith(uploadDir) || !Files.isRegularFile(target)) {
            return ResponseEntity.notFound().build();
        }
        try {
            Resource resource = new UrlResource(target.toUri());
            String mimeType = Files.probeContentType(target);
            MediaType mediaType = mimeType != null ? MediaType.parseMediaType(mimeType) : MediaType.APPLICATION_OCTET_STREAM;
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                    .contentType(mediaType)
                    .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate());
            if (download) {
                builder.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"");
            }
            return builder.body(resource);
        } catch (IOException ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping("/messages/{messageId}/share")
    @ResponseBody
    public ResponseEntity<?> shareMessage(@PathVariable("messageId") Long messageId,
                                          @RequestParam("targetGroupId") Long targetGroupId,
                                          @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            ChatMessageDto shared = chatService.shareMessage(messageId, targetGroupId, currentUser.getId());
            messagingTemplate.convertAndSend("/topic/groups/" + targetGroupId, shared);
            return ResponseEntity.ok(shared);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/messages/{messageId}")
    @ResponseBody
    public ResponseEntity<?> deleteMessage(@PathVariable("messageId") Long messageId,
                                           @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            Long msgGroupId = chatService.getMessageGroupId(messageId);
            chatService.deleteMessage(messageId, currentUser.getId());
            if (msgGroupId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/groups/" + msgGroupId + "/events",
                        ChatEventDto.deleted(messageId, msgGroupId));
            }
            return ResponseEntity.ok(Map.of("success", true));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/messages/{messageId}/react")
    @ResponseBody
    public ResponseEntity<?> addReaction(@PathVariable("messageId") Long messageId,
                                         @RequestParam("type") String reactionType,
                                         @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            Long msgGroupId = chatService.getMessageGroupId(messageId);
            Map<String, Integer> reactions = chatService.addReaction(messageId, currentUser.getId(), reactionType);
            if (msgGroupId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/groups/" + msgGroupId + "/events",
                        ChatEventDto.reaction(messageId, msgGroupId, reactions, currentUser.getId(), reactionType));
            }
            return ResponseEntity.ok(Map.of(
                    "reactions", reactions,
                    "messageId", messageId,
                    "currentUserReaction", reactionType
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/messages/{messageId}/react")
    @ResponseBody
    public ResponseEntity<?> removeReaction(@PathVariable("messageId") Long messageId,
                                            @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            Long msgGroupId = chatService.getMessageGroupId(messageId);
            Map<String, Integer> reactions = chatService.removeReaction(messageId, currentUser.getId());
            if (msgGroupId != null) {
                messagingTemplate.convertAndSend(
                        "/topic/groups/" + msgGroupId + "/events",
                        ChatEventDto.reaction(messageId, msgGroupId, reactions, currentUser.getId(), null));
            }
            return ResponseEntity.ok(Map.of("reactions", reactions, "messageId", messageId));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}
