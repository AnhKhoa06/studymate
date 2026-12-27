package com.studymate.chat;

import com.studymate.chat.entity.ChatMessage;
import com.studymate.chat.repository.ChatMessageRepository;
import com.studymate.group.entity.StudyGroup;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ChatMessageRepositoryTest {

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private StudyGroupRepository studyGroupRepository;

    @Autowired
    private UserRepository userRepository;

    private StudyGroup group;
    private User sender;

    @BeforeEach
    void setUp() {
        chatMessageRepository.deleteAll();
        studyGroupRepository.deleteAll();
        userRepository.deleteAll();

        sender = new User();
        sender.setEmail("chat.repo@studymate.test");
        sender.setPasswordHash("hashed");
        sender.setFullName("Sender");
        sender.setRole(Role.STUDENT);
        sender.setEnabled(true);
        sender.setCreatedAt(LocalDateTime.now());
        sender = userRepository.save(sender);

        LocalDateTime now = LocalDateTime.now();
        group = new StudyGroup();
        group.setName("Nhom Chat");
        group.setSubjectCode("INT2204");
        group.setSubjectName("OOP");
        group.setMaxMembers(5);
        group.setLeaderId(sender.getId());
        group.setCreatedAt(now);
        group.setUpdatedAt(now);
        group = studyGroupRepository.save(group);

        for (int i = 1; i <= 5; i++) {
            ChatMessage m = new ChatMessage();
            m.setGroupId(group.getId());
            m.setSenderId(sender.getId());
            m.setContent("Tin nhan " + i);
            m.setSentAt(now.plusMinutes(i));
            chatMessageRepository.save(m);
        }
    }

    @Test
    @DisplayName("findByGroupIdOrderBySentAtDesc phan trang dung thu tu moi nhat truoc")
    void findByGroupIdOrderBySentAtDesc_paginatesNewestFirst() {
        Page<ChatMessage> page0 = chatMessageRepository.findByGroupIdOrderBySentAtDesc(
                group.getId(), PageRequest.of(0, 3));
        Page<ChatMessage> page1 = chatMessageRepository.findByGroupIdOrderBySentAtDesc(
                group.getId(), PageRequest.of(1, 3));

        assertThat(page0.getTotalElements()).isEqualTo(5);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).extracting(ChatMessage::getContent)
                .containsExactly("Tin nhan 5", "Tin nhan 4", "Tin nhan 3");
        assertThat(page1.getContent()).extracting(ChatMessage::getContent)
                .containsExactly("Tin nhan 2", "Tin nhan 1");
    }

    @Test
    @DisplayName("findRecentTextMessages bo qua tin chi co anh/trong va tra dung gioi han")
    void findRecentTextMessages_skipsBlankAndRespectsLimit() {
        ChatMessage imageOnly = new ChatMessage();
        imageOnly.setGroupId(group.getId());
        imageOnly.setSenderId(sender.getId());
        imageOnly.setContent("   ");
        imageOnly.setImageUrl("/chat/images/demo.png");
        imageOnly.setSentAt(LocalDateTime.now().plusMinutes(10));
        chatMessageRepository.save(imageOnly);

        var recent = chatMessageRepository.findRecentTextMessages(group.getId(), PageRequest.of(0, 3));

        assertThat(recent).extracting(ChatMessage::getContent)
                .containsExactly("Tin nhan 5", "Tin nhan 4", "Tin nhan 3");
    }
}
