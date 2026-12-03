package com.pickong.notification.adapter.in.event;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pickong.TestcontainersConfiguration;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.application.port.in.ConversationCommandUseCase;
import com.pickong.conversation.application.port.in.MessageUseCase;
import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.out.PushSenderPort;
import com.pickong.social.application.port.in.RelationCommandUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 팔로우 · 메시지가 커밋된 뒤 별도 스레드에서 기기 푸시가 나가는지 (#383). 실제 커밋이 필요해 테스트를 트랜잭션으로 감싸지 않고,
 * FCM 발송기만 가짜로 바꿔 무엇을 보냈는지 봅니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PushEventIntegrationTest {

    @MockitoBean
    PushSenderPort sender;

    @Autowired
    RelationCommandUseCase relations;

    @Autowired
    ConversationCommandUseCase conversations;

    @Autowired
    MessageUseCase messages;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdUsers = new ArrayList<>();
    private long owner;
    private long jimin;

    @BeforeEach
    void setUp() {
        owner = insertUser();
        jimin = insertUser();
        when(sender.send(any(), any())).thenReturn(List.of());
    }

    @AfterEach
    void cleanUp() {
        for (Long id : createdUsers) {
            jdbc.update("DELETE FROM conversations WHERE id IN (SELECT conversation_id FROM conversation_members WHERE user_id = ?)", id);
        }
        for (Long id : createdUsers) {
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("팔로우 → 팔로우된 회원의 기기로 FOLLOW 푸시")
    void follow() {
        long device = insertDevice(owner, "owner-phone", true);

        relations.follow(jimin, usernameOf(owner));

        verify(sender, timeout(5000)).send(argThat(targets -> targets.equals(List.of(
                new PushTarget(device, owner, "owner-phone")))), argThat(m -> m.type().equals("FOLLOW")
                && m.body().equals(usernameOf(jimin) + "님이 회원님을 팔로우했어요.")));
    }

    @Test
    @DisplayName("기기별 푸시를 껐거나, 푸시 설정의 새 팔로워를 껐으면 보내지 않음")
    void respectsSettings() {
        insertDevice(owner, "owner-off", false);
        long other = insertUser();
        insertDevice(other, "other-on", true);
        jdbc.update("INSERT INTO user_settings (user_id, notification_follow) VALUES (?, FALSE)", other);

        relations.follow(jimin, usernameOf(owner));
        relations.follow(jimin, usernameOf(other));

        verify(sender, after(1500).never()).send(any(), any());
    }

    @Test
    @DisplayName("정상(ACTIVE)이 아닌 회원에게는 보내지 않음")
    void inactiveRecipient() {
        insertDevice(owner, "owner-phone", true);
        relations.follow(jimin, usernameOf(owner));
        verify(sender, timeout(5000)).send(any(), any());

        long suspended = insertUser();
        insertDevice(suspended, "suspended-phone", true);
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", suspended);
        relations.follow(jimin, usernameOf(suspended));

        verify(sender, after(1500).never()).send(argThat(t -> t.stream().anyMatch(x -> x.userId() == suspended)), any());
    }

    @Test
    @DisplayName("1:1 메시지 → 상대 기기로 보낸 사람 아이디가 제목인 MESSAGE 푸시. 보낸 사람 기기로는 보내지 않음")
    void directMessage() {
        insertDevice(jimin, "jimin-phone", true);
        long ownerDevice = insertDevice(owner, "owner-phone", true);
        long conversationId = conversations.openDirect(jimin, usernameOf(owner)).conversation().id();

        messages.send(new SendMessageCommand(jimin, conversationId, UUID.randomUUID(), "안녕하세요"));

        verify(sender, timeout(5000)).send(argThat(targets -> targets.equals(List.of(
                new PushTarget(ownerDevice, owner, "owner-phone")))), argThat(m -> m.type().equals("MESSAGE")
                && m.title().equals(usernameOf(jimin)) && m.body().equals("안녕하세요")
                && m.link().equals("/messages/" + conversationId)));
        verify(sender, never()).send(argThat(t -> t.stream().anyMatch(x -> x.userId() == jimin)), any());
    }

    @Test
    @DisplayName("대화방 알림을 끈 회원에게는 메시지 푸시를 보내지 않음")
    void mutedConversation() {
        insertDevice(owner, "owner-phone", true);
        long conversationId = conversations.openDirect(jimin, usernameOf(owner)).conversation().id();
        jdbc.update("UPDATE conversation_members SET muted = TRUE WHERE conversation_id = ? AND user_id = ?",
                conversationId, owner);

        messages.send(new SendMessageCommand(jimin, conversationId, UUID.randomUUID(), "안녕하세요"));

        verify(sender, after(1500).never()).send(any(), any());
    }

    private long insertDevice(long userId, String token, boolean pushEnabled) {
        return jdbc.queryForObject("""
                INSERT INTO user_devices (user_id, device_token, platform, name, push_enabled) VALUES (?, ?, 'WEB', '테스트', ?)
                RETURNING id
                """, Long.class, userId, token, pushEnabled);
    }

    private long insertUser() {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        createdUsers.add(id);
        return id;
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }
}
