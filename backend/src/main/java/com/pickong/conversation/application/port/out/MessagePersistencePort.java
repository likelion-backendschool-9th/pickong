package com.pickong.conversation.application.port.out;

import com.pickong.conversation.domain.model.Message;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * 메시지 저장소. "볼 수 있는 메시지"는 지우지 않았고 {@code visibleFrom}(1:1의 참여 시각) 이후에 보낸 메시지입니다.
 * {@code visibleFrom}이 null이면(그룹) 처음부터입니다. {@code viewerId}에게 숨긴 메시지(보낼 때 차단 사이였음, #256)는 뺍니다.
 */
public interface MessagePersistencePort {

    Optional<Long> findLatestVisibleId(long conversationId, OffsetDateTime visibleFrom, long viewerId);

    boolean existsVisible(long conversationId, long messageId, OffsetDateTime visibleFrom, long viewerId);

    /**
     * 대화방의 마지막 메시지 id. 누구에게 숨긴 메시지든 셉니다(지운 메시지는 뺌).
     * 그룹에 새로 들어오는 사람은 그 전에 보낸 메시지의 숨김 대상이 아니므로, 들어올 때까지를 읽은 것으로 둘 때 씁니다.
     */
    Optional<Long> findLatestId(long conversationId);

    /** 이 메시지를 이 회원들에게 숨깁니다 (보낼 때 보낸 사람과 차단 사이, #256). 차단을 풀어도 그대로입니다. */
    void hideFrom(long messageId, Collection<Long> userIds);

    /** 이 사진(media_files.id)을 붙인 메시지가 있는지 (지운 메시지 포함, 사진 한 장은 메시지 하나에만) */
    boolean existsByImageMediaId(long mediaId);

    /** @return 저장한 메시지의 id */
    long save(Message message);

    /** 이 회원이 이 clientMessageId로 이미 보낸 메시지 (대화방과 관계없이, UNIQUE(sender_id, client_message_id)) */
    Optional<StoredMessage> findBySenderAndClientMessageId(long senderId, UUID clientMessageId);

    record StoredMessage(long id, long conversationId) {
    }
}
