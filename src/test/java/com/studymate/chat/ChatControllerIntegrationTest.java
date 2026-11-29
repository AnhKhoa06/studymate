package com.studymate.chat;

import com.studymate.chat.repository.ChatMessageRepository;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void tearDown() {
        chatMessageRepository.deleteAll();
        groupMemberRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Chưa đăng nhập vào /chat bị chuyển hướng về /login")
    void unauthenticatedAccess_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/chat"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("Người ngoài nhóm không đọc hay gửi được tin nhắn (403); thành viên gửi và mở lại trang vẫn thấy lịch sử")
    void chatAuthorization_andHistoryPersistence() throws Exception {
        User member = createUser("chat.member@studymate.test", "Thanh Vien");
        User outsider = createUser("chat.outsider@studymate.test", "Nguoi Ngoai");

        LocalDateTime now = LocalDateTime.now();
        StudyGroup group = new StudyGroup();
        group.setName("Nhóm Chat OOP");
        group.setSubjectCode("INT2204");
        group.setSubjectName("OOP");
        group.setMaxMembers(5);
        group.setLeaderId(member.getId());
        group.setCreatedAt(now);
        group.setUpdatedAt(now);
        group = studyGroupRepository.save(group);

        GroupMember gm = new GroupMember();
        gm.setGroup(group);
        gm.setUserId(member.getId());
        gm.setJoinedAt(now);
        groupMemberRepository.save(gm);

        // Nguoi ngoai xem lich su chat cua nhom bi 403
        mockMvc.perform(get("/chat").param("groupId", group.getId().toString())
                        .with(user(toPrincipal(outsider))))
                .andExpect(status().isForbidden());

        // Nguoi ngoai gui tin nhan vao nhom bi 403
        mockMvc.perform(post("/chat/" + group.getId() + "/messages")
                        .with(user(toPrincipal(outsider))).with(csrf())
                        .param("content", "Tin nhan xam nhap"))
                .andExpect(status().isForbidden());

        // Thanh vien gui tin nhan thanh cong
        mockMvc.perform(post("/chat/" + group.getId() + "/messages")
                        .with(user(toPrincipal(member))).with(csrf())
                        .param("content", "Chào cả nhóm, tối nay học lúc 8h nhé!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/chat?groupId=" + group.getId()));

        // Mo lai trang /chat van thay lich su tin nhan
        mockMvc.perform(get("/chat").param("groupId", group.getId().toString())
                        .with(user(toPrincipal(member))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chào cả nhóm, tối nay học lúc 8h nhé!")));
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("pass12345"));
        u.setFullName(fullName);
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private CurrentUser toPrincipal(User user) {
        return new CurrentUser(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                user.getRole(),
                user.isEnabled(),
                true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}
