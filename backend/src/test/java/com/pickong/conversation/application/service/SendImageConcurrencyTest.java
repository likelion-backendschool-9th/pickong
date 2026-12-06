package com.pickong.conversation.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.application.port.in.ConversationCommandUseCase;
import com.pickong.conversation.application.port.in.MessageUseCase;
import com.pickong.conversation.domain.ConversationErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 같은 채팅 사진(mediaId)으로 보내기 두 개가 동시에 들어와도 메시지는 하나만 저장된다 (#239, #230 후속).
 * 보내기는 사진 행을 FOR UPDATE로 잠근 뒤 '이미 보낸 사진'을 확인하므로, 뒤 요청은 앞 트랜잭션이 끝날 때까지 기다렸다가
 * 409 MESSAGE_IMAGE_IN_USE가 됩니다(UNIQUE uk_messages_attachment_media도 같은 오류로 막음).
 * 트랜잭션 두 개가 실제로 겹쳐야 하므로 롤백하지 않고, 만든 행을 지워 정리합니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SendImageConcurrencyTest {

    @Autowired
    MessageUseCase messages;

    @Autowired
    ConversationCommandUseCase conversations;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> users = new ArrayList<>();
    private long me;
    private String friendName;
    private String otherName;

    @BeforeEach
    void setUp() {
        me = insertUser(randomUsername());
        friendName = randomUsername();
        insertUser(friendName);
        otherName = randomUsername();
        insertUser(otherName);
    }

    @AfterEach
    void cleanUp() {
        // 사진을 붙인 메시지가 사진 기록을 RESTRICT로 붙잡고 있어 메시지 → 사진 → 회원(대화방은 CASCADE) 순서로 지웁니다
        users.forEach(id -> jdbc.update("DELETE FROM messages WHERE sender_id = ?", id));
        users.forEach(id -> jdbc.update("DELETE FROM media_files WHERE user_id = ?", id));
        users.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @RepeatedTest(5)
    @DisplayName("다른 대화방 두 곳에 같은 사진을 동시에: 대화방 잠금이 겹치지 않아도 사진 행 잠금으로 하나만 저장, 다른 쪽은 409")
    void sameImageToTwoConversations() throws Exception {
        long friendRoom = conversations.openDirect(me, friendName).conversation().id();
        long otherRoom = conversations.openDirect(me, otherName).conversation().id();
        long photo = insertMessagePhoto(me);

        List<Outcome> outcomes = runTogether(
                () -> messages.send(imageMessage(friendRoom, photo)),
                () -> messages.send(imageMessage(otherRoom, photo)));

        assertOneSavedOtherInUse(outcomes, photo);
    }

    @RepeatedTest(5)
    @DisplayName("같은 대화방에 같은 사진을 다른 clientMessageId로 동시에: 하나만 저장, 다른 쪽은 409")
    void sameImageTwiceInOneConversation() throws Exception {
        long room = conversations.openDirect(me, friendName).conversation().id();
        long photo = insertMessagePhoto(me);

        List<Outcome> outcomes = runTogether(
                () -> messages.send(imageMessage(room, photo)),
                () -> messages.send(imageMessage(room, photo)));

        assertOneSavedOtherInUse(outcomes, photo);
    }

    private void assertOneSavedOtherInUse(List<Outcome> outcomes, long photo) {
        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        assertThat(outcomes).filteredOn(o -> !o.succeeded())
                .singleElement()
                .extracting(Outcome::errorCode)
                .isEqualTo(ConversationErrorCode.MESSAGE_IMAGE_IN_USE);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM messages WHERE attachment_media_id = ?", Integer.class, photo))
                .isEqualTo(1);
    }

    /** 두 작업을 시작 신호에 맞춰 동시에 실행하고, 각각 성공했는지 · 어떤 업무 오류였는지 돌려줍니다 */
    private static List<Outcome> runTogether(Runnable first, Runnable second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Void>> futures = new ArrayList<>();
            for (Runnable task : List.of(first, second)) {
                Callable<Void> call = () -> {
                    start.await();
                    task.run();
                    return null;
                };
                futures.add(pool.submit(call));
            }
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Void> future : futures) {
                try {
                    future.get(10, TimeUnit.SECONDS);
                    outcomes.add(new Outcome(true, null));
                } catch (ExecutionException e) {
                    if (!(e.getCause() instanceof BusinessException business)) {
                        throw e;
                    }
                    outcomes.add(new Outcome(false, business.getErrorCode()));
                }
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private SendMessageCommand imageMessage(long conversationId, long mediaId) {
        return new SendMessageCommand(me, conversationId, UUID.randomUUID(), "", mediaId);
    }

    /** 업로드 확인까지 끝난 채팅 사진 */
    private long insertMessagePhoto(long userId) {
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, purpose, storage_key, mime_type, size_bytes)
                VALUES (?, 'UPLOADED', 'MESSAGE', ?, 'image/webp', 1024) RETURNING id
                """, Long.class, userId, "messages/" + UUID.randomUUID() + ".webp");
    }

    private long insertUser(String username) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        users.add(id);
        return id;
    }

    private static String randomUsername() {
        return "x" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private record Outcome(boolean succeeded, Object errorCode) {
    }
}
