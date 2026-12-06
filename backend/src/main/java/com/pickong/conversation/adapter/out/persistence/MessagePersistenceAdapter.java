package com.pickong.conversation.adapter.out.persistence;

import com.pickong.common.error.BusinessException;
import com.pickong.conversation.adapter.out.persistence.entity.MessageJpaEntity;
import com.pickong.conversation.adapter.out.persistence.repository.MessageJpaRepository;
import com.pickong.conversation.application.port.out.MessagePersistencePort;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.conversation.domain.model.Message;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MessagePersistenceAdapter implements MessagePersistencePort {

    /** 사진 한 장은 메시지 하나에만 (V28) */
    private static final String ATTACHMENT_MEDIA_UNIQUE = "uk_messages_attachment_media";
    /** 붙인 장소는 places에 있어야 함 (V34) */
    private static final String ATTACHMENT_PLACE_FK = "fk_messages_attachment_place";
    /** 붙인 게시물은 feeds에 있어야 함 (V36). 작성자가 지우면 실제 삭제라 보내는 사이에 사라질 수 있음 */
    private static final String ATTACHMENT_FEED_FK = "fk_messages_attachment_feed";

    private final MessageJpaRepository messages;
    private final JsonMapper json;

    public MessagePersistenceAdapter(MessageJpaRepository messages, JsonMapper json) {
        this.messages = messages;
        this.json = json;
    }

    /** visibleFrom이 null이면(그룹) 처음부터 */
    @Override
    public Optional<Long> findLatestVisibleId(long conversationId, OffsetDateTime visibleFrom, long viewerId) {
        return visibleFrom == null
                ? messages.findLatestIdFromStart(conversationId, viewerId)
                : messages.findLatestVisibleId(conversationId, visibleFrom, viewerId);
    }

    @Override
    public Optional<Long> findLatestId(long conversationId) {
        return messages.findLatestId(conversationId);
    }

    @Override
    public boolean existsVisible(long conversationId, long messageId, OffsetDateTime visibleFrom, long viewerId) {
        return visibleFrom == null
                ? messages.existsFromStart(conversationId, messageId, viewerId)
                : messages.existsVisible(conversationId, messageId, visibleFrom, viewerId);
    }

    @Override
    public void hideFrom(long messageId, Collection<Long> userIds) {
        userIds.forEach(userId -> messages.hideFrom(messageId, userId));
    }

    @Override
    public boolean existsByImageMediaId(long mediaId) {
        return messages.existsByAttachmentMediaId(mediaId);
    }

    /**
     * 안내 메시지는 SystemEvent를 JSON으로 저장합니다(system_payload).
     * 바로 flush해서, 이미 다른 메시지에 쓴 사진이면 UNIQUE 위반을 여기서 409 MESSAGE_IMAGE_IN_USE로 바꿉니다
     * (보통은 사진 행 잠금 뒤의 확인이 먼저 막고, 이것은 그 확인을 지나친 경우의 마지막 방어).
     * 보낼 수 있는지 확인한 뒤 저장 전에 장소 · 게시물 행이 실제로 지워지면 FK 위반이 나는데, 이것도 404
     * PLACE_NOT_FOUND · POST_NOT_FOUND로 바꿉니다.
     * 다른 위반은 그대로 둡니다.
     */
    @Override
    public long save(Message message) {
        String payload = message.getSystemEvent() == null ? null : json.writeValueAsString(message.getSystemEvent());
        try {
            return messages.saveAndFlush(MessageJpaEntity.from(message, payload)).getId();
        } catch (DataIntegrityViolationException e) {
            String cause = String.valueOf(e.getMostSpecificCause().getMessage());
            if (cause.contains(ATTACHMENT_MEDIA_UNIQUE)) {
                throw new BusinessException(ConversationErrorCode.MESSAGE_IMAGE_IN_USE);
            }
            if (cause.contains(ATTACHMENT_PLACE_FK)) {
                throw new BusinessException(ConversationErrorCode.PLACE_NOT_FOUND);
            }
            if (cause.contains(ATTACHMENT_FEED_FK)) {
                throw new BusinessException(ConversationErrorCode.POST_NOT_FOUND);
            }
            throw e;
        }
    }

    @Override
    public Optional<StoredMessage> findBySenderAndClientMessageId(long senderId, UUID clientMessageId) {
        return messages.findBySenderIdAndClientMessageId(senderId, clientMessageId)
                .map(m -> new StoredMessage(m.getId(), m.getConversationId()));
    }
}
