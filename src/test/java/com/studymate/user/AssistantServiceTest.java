package com.studymate.user;

import com.studymate.common.security.CurrentUser;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.StructuredChecklistDto;
import com.studymate.user.entity.AiRequest;
import com.studymate.user.entity.AiRequestType;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.AiRequestRepository;
import com.studymate.user.repository.UserRepository;
import com.studymate.user.service.AssistantService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantServiceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AssistantService assistantService;

    @Autowired
    private AiRequestRepository aiRequestRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void tearDown() {
        aiRequestRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void assistantEndpoint_requiresAuthenticationAndHandlesFallbackGracefully() throws Exception {
        mockMvc.perform(get("/assistant"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        User student = createStudent("ai.student@studymate.test");
        CurrentUser principal = toPrincipal(student);

        mockMvc.perform(get("/assistant").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("history"));

        mockMvc.perform(post("/assistant/ask")
                        .with(user(principal))
                        .with(csrf())
                        .param("question", "Lập kế hoạch ôn tập OOP 2 giờ"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/assistant"))
                .andExpect(flash().attributeExists("latestResponse"));

        assertThat(aiRequestRepository.findTop10ByUserIdOrderByCreatedAtDesc(student.getId())).hasSize(1);
    }

    @Test
    void contractMethods_explainMatchAndSummarizeChecklist_workWithFallback() {
        User student = createStudent("ai.contract@studymate.test");

        AssistantResponseDto matchRes = assistantService.explainMatch(
                student.getId(), "An", "Bình", 86, "Chung môn INT1434, rảnh sáng thứ 3");
        assertThat(matchRes.type()).isEqualTo(AiRequestType.MATCH_EXPLAIN);
        assertThat(matchRes.answer()).contains("86/100");

        AssistantResponseDto chatRes = assistantService.summarizeChatToChecklist(
                student.getId(), "Nhóm OOP", List.of("An vẽ class diagram", "Bình viết unit test"));
        assertThat(chatRes.type()).isEqualTo(AiRequestType.CHAT_CHECKLIST);
        assertThat(chatRes.answer()).contains("- [ ]");

        StructuredChecklistDto structured = assistantService.extractStructuredChecklist(
                student.getId(), "Nhóm OOP", List.of("An vẽ class diagram", "Bình viết unit test"));
        assertThat(structured.groupName()).isEqualTo("Nhóm OOP");
        assertThat(structured.items()).isNotEmpty();
        assertThat(structured.items().get(0)).contains("An vẽ class diagram");
    }

    @Test
    void structuredApiEndpoints_enforceAuthCsrfGuardrailAndRefine() throws Exception {
        // Chưa đăng nhập bị chặn
        mockMvc.perform(post("/assistant/api/ask")
                        .with(csrf())
                        .param("question", "Hôm nay ăn gì?"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        User student = createStudent("ai.api@studymate.test");
        CurrentUser principal = toPrincipal(student);

        // Thiếu CSRF bị 403
        mockMvc.perform(post("/assistant/api/ask")
                        .with(user(principal))
                        .param("question", "Hôm nay ăn gì?"))
                .andExpect(status().isForbidden());

        // Câu hỏi ngoài phạm vi bị Guardrail chặn và gợi ý hợp lệ
        mockMvc.perform(post("/assistant/api/ask")
                        .with(user(principal))
                        .with(csrf())
                        .param("question", "Giá vàng hôm nay bao nhiêu?"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("OUT_OF_SCOPE"))
                .andExpect(jsonPath("$.outcome").value("OUT_OF_SCOPE"))
                .andExpect(jsonPath("$.suggestions").isNotEmpty());

        // Case 2: Refine phòng với giờ không hợp lệ bị 400 báo lỗi rõ
        mockMvc.perform(post("/assistant/api/refine-rooms")
                        .with(user(principal))
                        .with(csrf())
                        .param("date", LocalDateTime.now().plusDays(1).toLocalDate().toString())
                        .param("startTime", "16:00")
                        .param("endTime", "14:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());

        // Checklist API trả danh sách có cấu trúc cho người dùng sửa
        mockMvc.perform(post("/assistant/api/checklist")
                        .with(user(principal))
                        .with(csrf())
                        .param("groupName", "Nhóm OOP")
                        .param("chatContent", "Minh làm ERD\nLan kiểm thử bảo mật"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("GROUP_CHECKLIST"))
                .andExpect(jsonPath("$.checklistItems").isArray())
                .andExpect(jsonPath("$.checklistItems[0]").exists());
    }

    @Test
    void rateLimit_enforcedAfterThresholdWithoutCrashing() {
        User student = createStudent("ai.ratelimit@studymate.test");
        for (int i = 0; i < 20; i++) {
            AiRequest req = new AiRequest();
            req.setUserId(student.getId());
            req.setRequestType(AiRequestType.STUDY_QA);
            req.setPromptSummary("Q" + i);
            req.setResponseText("A" + i);
            req.setUsedFallback(true);
            req.setCreatedAt(LocalDateTime.now().minusMinutes(5));
            aiRequestRepository.save(req);
        }

        AssistantResponseDto limited = assistantService.askStudyAssistant(student.getId(), "Hỏi vượt ngưỡng");
        assertThat(limited.rateLimited()).isTrue();
        assertThat(limited.fallbackUsed()).isTrue();
        assertThat(limited.answer()).contains("giới hạn");
    }

    private User createStudent(String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Secret123!"));
        u.setFullName("AI Student");
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private CurrentUser toPrincipal(User u) {
        return new CurrentUser(
                u.getId(), u.getEmail(), u.getPasswordHash(), u.getFullName(),
                u.getRole(), u.isEnabled(),
                List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))
        );
    }
}
