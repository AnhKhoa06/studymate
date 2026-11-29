package com.studymate.group;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.entity.GroupInvitation;
import com.studymate.group.entity.InvitationStatus;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupInvitationRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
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
class GroupControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private GroupInvitationRepository groupInvitationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void tearDown() {
        groupInvitationRepository.deleteAll();
        groupMemberRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Chưa đăng nhập vào /groups bị chuyển hướng về /login")
    void unauthenticatedAccess_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/groups"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("MANAGER và ADMIN không được vào /groups (403)")
    void nonStudentRole_forbidden() throws Exception {
        User manager = createUser("mgr.group@studymate.test", "Manager", Role.MANAGER);
        User admin = createUser("adm.group@studymate.test", "Admin", Role.ADMIN);

        mockMvc.perform(get("/groups").with(user(toPrincipal(manager))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/groups").with(user(toPrincipal(admin))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /groups không có CSRF token bị 403")
    void createGroupWithoutCsrf_forbidden() throws Exception {
        User student = createUser("s1@studymate.test", "Sinh Vien 1", Role.STUDENT);

        mockMvc.perform(post("/groups").with(user(toPrincipal(student)))
                        .param("name", "Nhom Khong CSRF")
                        .param("subjectCode", "INT2204")
                        .param("subjectName", "OOP")
                        .param("maxMembers", "5"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Luồng đầy đủ: tạo nhóm -> mời -> chấp nhận -> người ngoài bị 403 -> trưởng nhóm xóa thành viên")
    void fullGroupLifecycle_andOwnershipChecks() throws Exception {
        User leader = createUser("leader.g@studymate.test", "Truong Nhom", Role.STUDENT);
        User member = createUser("member.g@studymate.test", "Thanh Vien", Role.STUDENT);
        User outsider = createUser("outsider.g@studymate.test", "Nguoi Ngoai", Role.STUDENT);

        // 1. Truong nhom tao nhom
        mockMvc.perform(post("/groups").with(user(toPrincipal(leader))).with(csrf())
                        .param("name", "Nhóm Ôn Thi OOP")
                        .param("subjectCode", "INT2204")
                        .param("subjectName", "Lập trình hướng đối tượng")
                        .param("maxMembers", "5")
                        .param("description", "Cùng ôn tập"))
                .andExpect(status().is3xxRedirection());

        StudyGroup group = studyGroupRepository.findAll().getFirst();
        assertThat(group.getLeaderId()).isEqualTo(leader.getId());
        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), leader.getId())).isTrue();

        // 2. Nguoi ngoai nhom xem chi tiet nhom bi 403
        mockMvc.perform(get("/groups/" + group.getId()).with(user(toPrincipal(outsider))))
                .andExpect(status().isForbidden());

        // 3. Nguoi ngoai nhom moi thanh vien bi 403
        mockMvc.perform(post("/groups/" + group.getId() + "/invite")
                        .with(user(toPrincipal(outsider))).with(csrf())
                        .param("email", member.getEmail()))
                .andExpect(status().isForbidden());

        // 4. Truong nhom moi thanh vien
        mockMvc.perform(post("/groups/" + group.getId() + "/invite")
                        .with(user(toPrincipal(leader))).with(csrf())
                        .param("email", member.getEmail()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/groups/" + group.getId()));

        GroupInvitation inv = groupInvitationRepository.findAll().getFirst();
        assertThat(inv.getStatus()).isEqualTo(InvitationStatus.PENDING);

        // 5. Nguoi ngoai chap nhan loi moi cua nguoi khac bi 403
        mockMvc.perform(post("/groups/invitations/" + inv.getId() + "/accept")
                        .with(user(toPrincipal(outsider))).with(csrf()))
                .andExpect(status().isForbidden());

        // 6. Thanh vien chap nhan loi moi
        mockMvc.perform(post("/groups/invitations/" + inv.getId() + "/accept")
                        .with(user(toPrincipal(member))).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/groups"));

        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), member.getId())).isTrue();

        // 7. Thanh vien xem duoc chi tiet nhom
        mockMvc.perform(get("/groups/" + group.getId()).with(user(toPrincipal(member))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nhóm Ôn Thi OOP")));

        // 8. Thanh vien khong duoc xoa thanh vien khac (403)
        mockMvc.perform(post("/groups/" + group.getId() + "/remove-member")
                        .with(user(toPrincipal(member))).with(csrf())
                        .param("userId", leader.getId().toString()))
                .andExpect(status().isForbidden());

        // 9. Truong nhom xoa thanh vien
        mockMvc.perform(post("/groups/" + group.getId() + "/remove-member")
                        .with(user(toPrincipal(leader))).with(csrf())
                        .param("userId", member.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/groups/" + group.getId()));

        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), member.getId())).isFalse();
    }

    private User createUser(String email, String fullName, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("pass12345"));
        u.setFullName(fullName);
        u.setRole(role);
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
