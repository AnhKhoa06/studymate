package com.studymate.group;

import com.studymate.group.entity.GroupMember;
import com.studymate.group.entity.StudyGroup;
import com.studymate.group.repository.GroupMemberRepository;
import com.studymate.group.repository.StudyGroupRepository;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.User;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class GroupMemberRepositoryTest {

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private UserRepository userRepository;

    private User leader;
    private User member1;
    private User member2;
    private StudyGroup group;

    @BeforeEach
    void setUp() {
        groupMemberRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();

        leader  = createUser("leader@studymate.test");
        member1 = createUser("member1@studymate.test");
        member2 = createUser("member2@studymate.test");

        group = createGroup("Nhom OOP", "INT2204", leader);

        // Truong nhom cung co ban ghi trong group_members
        addMember(group, leader);
        addMember(group, member1);
        addMember(group, member2);
    }

    @Test
    @DisplayName("findUserIdsByGroupId tra ve dung danh sach userId cua nhom")
    void findUserIdsByGroupId_returnsAllMemberIds() {
        List<Long> ids = groupMemberRepository.findUserIdsByGroupId(group.getId());

        assertThat(ids).hasSize(3);
        assertThat(ids).containsExactlyInAnyOrder(leader.getId(), member1.getId(), member2.getId());
    }

    @Test
    @DisplayName("findUserIdsByGroupId voi nhom khong ton tai tra ve danh sach rong")
    void findUserIdsByGroupId_unknownGroup_returnsEmpty() {
        List<Long> ids = groupMemberRepository.findUserIdsByGroupId(99999L);

        assertThat(ids).isEmpty();
    }

    @Test
    @DisplayName("existsByGroupIdAndUserId tra true khi la thanh vien, false khi khong phai")
    void existsByGroupIdAndUserId_correctResults() {
        User outsider = createUser("outsider@studymate.test");

        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), leader.getId())).isTrue();
        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), member1.getId())).isTrue();
        assertThat(groupMemberRepository.existsByGroupIdAndUserId(group.getId(), outsider.getId())).isFalse();
    }

    @Test
    @DisplayName("countByGroupId tra ve dung so luong thanh vien")
    void countByGroupId_returnsCorrectCount() {
        assertThat(groupMemberRepository.countByGroupId(group.getId())).isEqualTo(3);
    }

    @Test
    @DisplayName("existsByIdAndLeaderId tra true khi dung truong nhom, false khi sai")
    void existsByIdAndLeaderId_correctResults() {
        assertThat(studyGroupRepository.existsByIdAndLeaderId(group.getId(), leader.getId())).isTrue();
        assertThat(studyGroupRepository.existsByIdAndLeaderId(group.getId(), member1.getId())).isFalse();
    }

    // --- Helper methods ---

    private User createUser(String email) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash("hashed");
        u.setFullName("Test User");
        u.setRole(Role.STUDENT);
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        return userRepository.save(u);
    }

    private StudyGroup createGroup(String name, String subjectCode, User groupLeader) {
        LocalDateTime now = LocalDateTime.now();
        StudyGroup g = new StudyGroup();
        g.setName(name);
        g.setSubjectCode(subjectCode);
        g.setSubjectName("Phat trien phan mem huong doi tuong");
        g.setMaxMembers(10);
        g.setLeaderId(groupLeader.getId());
        g.setCreatedAt(now);
        g.setUpdatedAt(now);
        return studyGroupRepository.save(g);
    }

    private GroupMember addMember(StudyGroup g, User user) {
        GroupMember gm = new GroupMember();
        gm.setGroup(g);
        gm.setUserId(user.getId());
        gm.setJoinedAt(LocalDateTime.now());
        return groupMemberRepository.save(gm);
    }
}
