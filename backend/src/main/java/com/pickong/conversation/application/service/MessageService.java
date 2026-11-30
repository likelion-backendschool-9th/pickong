package com.pickong.conversation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.ReadReceipt;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.application.port.in.MessageUseCase;
import com.pickong.conversation.application.port.out.ConversationPersistencePort;
import com.pickong.conversation.application.port.out.ConversationQueryPort;
import com.pickong.conversation.application.port.out.MessagePersistencePort;
import com.pickong.conversation.application.port.out.MessagePersistencePort.StoredMessage;
import com.pickong.conversation.application.port.out.MessagePushPort;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.conversation.domain.model.Conversation;
import com.pickong.conversation.domain.model.ConversationMember;
import com.pickong.conversation.domain.model.Message;
import com.pickong.conversation.domain.vo.MessageAttachment;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메시지 보내기 · 읽음 (blueprint 5.4.4). 실시간 전달은 MessagePushPort가 커밋 후에 합니다.
 * <p>차단한 · 차단당한 상대에게 보내기 거절은 user_blocks 마이그레이션(#179) 이후에 추가합니다.
 */
@Service
@Transactional
public class MessageService implements MessageUseCase {

    private final ConversationPersistencePort conversations;
    private final MessagePersistencePort messages;
    private final ConversationQueryPort queries;
    private final MessagePushPort push;
    private final MediaAttachmentUseCase media;
    private final Clock clock;

    public MessageService(ConversationPersistencePort conversations, MessagePersistencePort messages,
                          ConversationQueryPort queries, MessagePushPort push, MediaAttachmentUseCase media,
                          Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.queries = queries;
        this.push = push;
        this.media = media;
        this.clock = clock;
    }

    /**
     * 본문 확인(domain) → 대화방 행 잠금 → 시각 정하기 → 참여 확인 → 같은 clientMessageId 확인 → 첨부 확인(사진 · 장소)
     * → (1:1) 나간 상대 다시 참여 → 저장 · 대화방 시각 갱신 · 보낸 사람 읽음 위치 → 커밋 후 전달.
     * <p>잠금 덕분에 같은 대화방의 메시지는 id 순서대로 커밋되고, 같은 clientMessageId 두 개가 동시에 와도 하나만 저장됩니다.
     * 시각을 잠근 뒤에 정해서 id가 큰 메시지가 시각이 더 이르지 않게 합니다. 다시 참여 · 나가기도 같은 잠금을 거치므로,
     * '참여 시각 이후의 메시지만 보임' 경계가 메시지 순서와 어긋나지 않습니다.
     */
    @Override
    public void send(SendMessageCommand command) {
        Message.validateBody(command.text(), command.hasAttachment());

        Conversation conversation = conversations.findByIdForUpdate(command.conversationId())
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        OffsetDateTime now = OffsetDateTime.now(clock);
        ConversationMember sender = conversation.ensureActiveMember(command.senderId());

        Optional<StoredMessage> existing = messages.findBySenderAndClientMessageId(command.senderId(), command.clientMessageId());
        if (existing.isPresent()) {
            if (existing.get().conversationId() != command.conversationId()) {
                // 다른 대화방에서 이미 쓴 clientMessageId (프론트 오류)
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            push.resendToSender(loadSent(existing.get().id()));
            return;
        }

        // 다시 보내기는 위에서 끝나므로, 여기 오는 첨부는 처음 보내는 것 (사진이 이미 다른 메시지에 있으면 409)
        MessageAttachment attachment = attachment(command);

        for (ConversationMember left : conversation.membersToRejoinOnNewMessage()) {
            conversations.rejoin(left.getId(), now);
        }
        long id = messages.save(Message.write(command.conversationId(), command.senderId(), command.clientMessageId(),
                command.text(), attachment, now));
        conversations.touch(conversation.getId(), now);
        conversations.advanceLastRead(sender.getId(), id);

        push.pushMessage(conversation.recipientsOfNewMessage(), loadSent(id));
    }

    /**
     * 참여 확인 → 읽을 메시지 정하기(보낸 값 또는 마지막 메시지) → 앞으로 갈 때만 저장 → 실제로 옮겼으면 커밋 후 READ_UPDATED.
     * 동시에 들어온 요청끼리 뒤로 가지 않는 것은 저장소의 조건부 UPDATE가 보장합니다.
     */
    @Override
    public void markRead(long userId, long conversationId, Long lastReadMessageId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        ConversationMember me = conversation.ensureActiveMember(userId);
        OffsetDateTime visibleFrom = conversation.visibleFrom(me);

        Long target = lastReadMessageId;
        if (target == null) {
            target = messages.findLatestVisibleId(conversationId, visibleFrom).orElse(null);
            if (target == null) {
                return;
            }
        } else if (!messages.existsVisible(conversationId, target, visibleFrom)) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_NOT_FOUND);
        }

        long readTo = target;
        if (me.readUpTo(readTo) != me && conversations.advanceLastRead(me.getId(), readTo)) {
            queries.findUserPublicId(userId).ifPresent(publicId -> push.pushRead(conversation.activeMemberIds(),
                    new ReadReceipt(conversationId, publicId, readTo)));
        }
    }

    /** 첨부를 확인하고 내부 id로 바꿉니다. 없으면 null */
    private MessageAttachment attachment(SendMessageCommand command) {
        if (command.imageMediaId() != null) {
            ensureImageAttachable(command.senderId(), command.imageMediaId());
            return MessageAttachment.image(command.imageMediaId());
        }
        if (command.placeId() != null) {
            return MessageAttachment.place(queries.findShareablePlaceId(command.placeId())
                    .orElseThrow(() -> new BusinessException(ConversationErrorCode.PLACE_NOT_FOUND)));
        }
        return null;
    }

    /**
     * media: 내 사진 · 업로드 확인 끝 · 채팅용(MESSAGE)인지, 사진 행 잠금 → 다른 메시지에 이미 보낸 사진이면 409.
     * 사진 행 잠금이 이 트랜잭션 끝까지 유지되므로 같은 사진을 동시에 보내도 뒤 요청은 '이미 보낸 사진'에 걸립니다
     * (UNIQUE(attachment_media_id)가 한 번 더 막음). 대화방 행 → 사진 행 순서로만 잠가 교착이 생기지 않습니다.
     */
    private void ensureImageAttachable(long senderId, long mediaId) {
        media.ensureAttachableToMessage(senderId, mediaId);
        if (messages.existsByImageMediaId(mediaId)) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_IMAGE_IN_USE);
        }
    }

    private SentMessage loadSent(long messageId) {
        return queries.findSentMessage(messageId)
                .orElseThrow(() -> new IllegalStateException("방금 저장한 메시지를 읽지 못했습니다: " + messageId));
    }
}
