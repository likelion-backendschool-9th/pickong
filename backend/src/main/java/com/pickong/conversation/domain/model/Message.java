package com.pickong.conversation.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.conversation.domain.vo.AttachmentType;
import com.pickong.conversation.domain.vo.MessageAttachment;
import com.pickong.conversation.domain.vo.MessageType;
import com.pickong.conversation.domain.vo.SystemEvent;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 메시지 애그리거트. soft delete. 회원이 보낸 글(TEXT)과 그룹 안내(SYSTEM)가 있습니다.
 * 글에는 첨부 1개(사진 #230 · 장소 #236 · 게시물 #241)를 붙일 수 있고, 첨부가 있으면 본문은 선택입니다.
 * <p>{@code clientMessageId}는 프론트가 메시지마다 만드는 UUID로, 같은 값이 다시 오면 새로 저장하지 않습니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Message {

    /** 본문 최대 길이 (코드 포인트 기준, 한글 · 이모지 한 글자 = 1). DB의 char_length 제한과 같음 */
    public static final int TEXT_MAX = 2_000;

    private Long id;
    private Long conversationId;
    private Long senderId;
    private UUID clientMessageId;
    @Builder.Default
    private MessageType type = MessageType.TEXT;
    private String content;
    /** SYSTEM일 때만 */
    private SystemEvent systemEvent;
    /** 첨부 종류. 없으면 null */
    private AttachmentType attachmentType;
    /** 사진 첨부의 media_files.id (IMAGE일 때만) */
    private Long attachmentMediaId;
    /** 장소 첨부의 places.id (PLACE일 때만. 장소가 지워지면 DB에서 null) */
    private Long attachmentPlaceId;
    /** 게시물 첨부의 feeds.id (POST일 때만. 게시물이 지워지면 DB에서 null) */
    private Long attachmentFeedId;
    private OffsetDateTime deletedAt;
    private OffsetDateTime createdAt;

    /** 첨부 없는 새 메시지 */
    public static Message write(long conversationId, long senderId, UUID clientMessageId, String text, OffsetDateTime now) {
        return write(conversationId, senderId, clientMessageId, text, (MessageAttachment) null, now);
    }

    /**
     * 새 메시지. 본문은 받은 그대로 저장합니다(앞뒤 공백 · 줄바꿈 유지). 첨부가 있고 본문이 비었으면 본문 없이 저장합니다.
     *
     * @param attachment 붙일 사진 · 장소. 없으면 null. 쓸 수 있는지는 서비스가 먼저 확인합니다
     * @throws BusinessException 400 EMPTY_MESSAGE — 첨부 없이 본문이 비었거나 공백뿐, 400 MESSAGE_TOO_LONG — 2,000자 초과
     */
    public static Message write(long conversationId, long senderId, UUID clientMessageId, String text,
                                MessageAttachment attachment, OffsetDateTime now) {
        boolean hasAttachment = attachment != null;
        validateBody(text, hasAttachment);
        AttachmentType type = hasAttachment ? attachment.type() : null;
        return Message.builder()
                .conversationId(conversationId)
                .senderId(senderId)
                .clientMessageId(clientMessageId)
                .content(hasAttachment && (text == null || text.isBlank()) ? null : text)
                .attachmentType(type)
                .attachmentMediaId(type == AttachmentType.IMAGE ? attachment.targetId() : null)
                .attachmentPlaceId(type == AttachmentType.PLACE ? attachment.targetId() : null)
                .attachmentFeedId(type == AttachmentType.POST ? attachment.targetId() : null)
                .createdAt(now)
                .build();
    }

    /**
     * 그룹 안내 메시지. 보낸 사람은 그 일을 한 사람이고, clientMessageId는 서버가 만듭니다.
     */
    public static Message system(long conversationId, long actorId, SystemEvent event, OffsetDateTime now) {
        return Message.builder()
                .conversationId(conversationId)
                .senderId(actorId)
                .clientMessageId(UUID.randomUUID())
                .type(MessageType.SYSTEM)
                .systemEvent(event)
                .createdAt(now)
                .build();
    }

    /**
     * 본문 규칙만 확인합니다. 보내기는 대화방을 잠그기 전에 이것으로 먼저 거르고, 시각은 잠근 뒤에 정합니다.
     *
     * @throws BusinessException 400 EMPTY_MESSAGE — 비었거나 공백뿐, 400 MESSAGE_TOO_LONG — 2,000자 초과
     */
    public static void validateText(String text) {
        validateBody(text, false);
    }

    /**
     * 본문 규칙. 첨부가 있으면 본문은 비어도 되고, 있으면 길이만 확인합니다.
     *
     * @throws BusinessException 400 EMPTY_MESSAGE — 첨부 없이 비었거나 공백뿐, 400 MESSAGE_TOO_LONG — 2,000자 초과
     */
    public static void validateBody(String text, boolean hasAttachment) {
        if (text == null || text.isBlank()) {
            if (hasAttachment) {
                return;
            }
            throw new BusinessException(ConversationErrorCode.EMPTY_MESSAGE);
        }
        if (text.codePointCount(0, text.length()) > TEXT_MAX) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_TOO_LONG);
        }
    }
}
