package com.pickong.conversation.adapter.out.websocket;

import com.pickong.common.websocket.UserPushRelay;
import com.pickong.conversation.adapter.out.websocket.payload.DmEventPayload;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.ReadReceipt;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.application.port.out.MessagePushPort;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 대화 이벤트를 커밋 후에 /user/queue/dm으로 보냅니다 (blueprint 5.4.4 · 5.4.5).
 * <ul>
 *   <li>보낸 사람의 전송 확인(isMine=true)은 {@code sendLocal}로 이 서버에서 바로 보냅니다. 보낸 사람은 SEND를 처리한
 *       이 서버에 연결돼 있어 Redis 장애 중에도 확인이 갑니다</li>
 *   <li>모든 참여자(보낸 사람의 다른 서버 탭 포함)에게는 {@code publish}로 보냅니다. 같은 서버의 보낸 사람은 두 번 받을 수 있고
 *       프론트가 id로 중복을 없앱니다</li>
 *   <li>게시물 첨부는 받는 사람마다 볼 수 있는지가 달라서, 볼 수 있는 사람과 없는 사람(작성자만 있는 카드)으로 나눠 보냅니다 (#241)</li>
 * </ul>
 */
@Component
public class StompMessagePushAdapter implements MessagePushPort {

    static final String DM = "/queue/dm";

    private static final Logger log = LoggerFactory.getLogger(StompMessagePushAdapter.class);

    private final UserPushRelay relay;

    public StompMessagePushAdapter(UserPushRelay relay) {
        this.relay = relay;
    }

    @Override
    public void pushMessage(Collection<Long> recipientIds, SentMessage message) {
        List<Long> others = recipientIds.stream().filter(id -> id != message.senderId()).distinct().toList();
        afterCommit(() -> {
            DmEventPayload mine = mine(message);
            relay.sendLocal(message.senderId(), DM, mine);
            relay.publish(List.of(message.senderId()), DM, mine);
            publishToOthers(others, message);
        });
    }

    @Override
    public void resendToSender(SentMessage message) {
        afterCommit(() -> relay.sendLocal(message.senderId(), DM, mine(message)));
    }

    /** 안내 메시지: 받는 사람 모두에게 publish만 (보낸 사람의 전송 확인 없음). 그 일을 한 사람이 받으면 isMine=true */
    @Override
    public void pushSystemMessage(Collection<Long> recipientIds, SentMessage message) {
        List<Long> recipients = recipientIds.stream().distinct().toList();
        List<Long> others = recipients.stream().filter(id -> id != message.senderId()).toList();
        boolean actorReceives = recipients.contains(message.senderId());
        afterCommit(() -> {
            if (actorReceives) {
                relay.publish(List.of(message.senderId()), DM, mine(message));
            }
            publishToOthers(others, message);
        });
    }

    @Override
    public void pushConversationUpdated(Collection<Long> userIds, long conversationId) {
        List<Long> recipients = userIds.stream().distinct().toList();
        afterCommit(() -> relay.publish(recipients, DM, DmEventPayload.conversationUpdated(conversationId)));
    }

    /** 보낸 사람이 아닌 받는 사람들에게. 받을 메시지(게시물 카드)가 같은 사람끼리 묶어 한 번씩 publish */
    private void publishToOthers(List<Long> others, SentMessage message) {
        Map<MessageResult, List<Long>> byMessage = others.stream()
                .collect(Collectors.groupingBy(message::messageFor, LinkedHashMap::new, Collectors.toList()));
        byMessage.forEach((m, userIds) -> relay.publish(userIds, DM,
                DmEventPayload.messageCreated(m.withMine(false), message.clientMessageId(), false)));
    }

    private static DmEventPayload mine(SentMessage message) {
        return DmEventPayload.messageCreated(message.messageFor(message.senderId()).withMine(true),
                message.clientMessageId(), true);
    }

    @Override
    public void pushRead(Collection<Long> recipientIds, ReadReceipt receipt) {
        List<Long> recipients = recipientIds.stream().distinct().toList();
        afterCommit(() -> relay.publish(recipients, DM, DmEventPayload.readUpdated(receipt)));
    }

    /** 트랜잭션 안이면 커밋 후에, 밖이면 바로 실행합니다. 전달 실패가 보내기 결과를 바꾸지 않게 예외는 로그만 남깁니다. */
    private static void afterCommit(Runnable task) {
        Runnable safe = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("대화 이벤트 전달 실패", e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safe.run();
                }
            });
        } else {
            safe.run();
        }
    }
}
