package com.pickong.conversation.adapter.in.websocket.payload;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.domain.ConversationErrorCode;
import java.util.UUID;

/**
 * SEND /app/dm.send 본문 (common 5.9):
 * {@code {"conversationId":"42","clientMessageId":"UUID","text":"안녕","attachment":null}}.
 * 사진은 {@code "attachment":{"type":"IMAGE","mediaId":"123"}}, 장소는 {@code {"type":"PLACE","placeId":"UUID"}},
 * 게시물은 {@code {"type":"POST","postId":"77"}}이고
 * 첨부가 있으면 글은 선택입니다. ID는 문자열입니다.
 */
public record SendMessagePayload(String conversationId, String clientMessageId, String text, AttachmentPayload attachment) {

    /**
     * @throws BusinessException 400 INVALID_INPUT — id 형식이 틀림 · 첨부 종류가 없음,
     *         400 ATTACHMENT_NOT_SUPPORTED — 모르는 첨부 종류
     */
    public SendMessageCommand toCommand(long senderId) {
        long conversation = PayloadIds.positiveLong(conversationId);
        UUID clientId = uuid(clientMessageId);
        if (attachment == null) {
            return new SendMessageCommand(senderId, conversation, clientId, text);
        }
        return switch (attachment.kind()) {
            case "IMAGE" -> new SendMessageCommand(senderId, conversation, clientId, text,
                    PayloadIds.positiveLong(attachment.mediaId()));
            case "PLACE" -> SendMessageCommand.withPlace(senderId, conversation, clientId, text, uuid(attachment.placeId()));
            case "POST" -> SendMessageCommand.withPost(senderId, conversation, clientId, text,
                    PayloadIds.positiveLong(attachment.postId()));
            default -> throw new BusinessException(ConversationErrorCode.ATTACHMENT_NOT_SUPPORTED);
        };
    }

    private static UUID uuid(String value) {
        try {
            if (value != null) {
                return UUID.fromString(value);
            }
        } catch (IllegalArgumentException ignored) {
            // 아래에서 INVALID_INPUT
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }

    /**
     * 첨부 하나. 사진(IMAGE) · 장소(PLACE) · 게시물(POST)을 받습니다.
     *
     * @param mediaId 사진: 업로드 확인까지 끝난 채팅용(MESSAGE) 사진 id (문자열)
     * @param placeId 장소: 장소의 공개 id (UUID 문자열)
     * @param postId  게시물: 게시물 id (문자열, 게시물 API의 id)
     */
    public record AttachmentPayload(String type, String mediaId, String placeId, String postId) {

        String kind() {
            if (type == null || type.isBlank()) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            return type;
        }
    }
}
