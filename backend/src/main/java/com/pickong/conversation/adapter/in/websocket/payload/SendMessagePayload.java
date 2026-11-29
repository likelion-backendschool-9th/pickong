package com.pickong.conversation.adapter.in.websocket.payload;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.domain.ConversationErrorCode;
import java.util.UUID;

/**
 * SEND /app/dm.send 본문 (common 5.9):
 * {@code {"conversationId":"42","clientMessageId":"UUID","text":"안녕","attachment":null}}.
 * 사진은 {@code "attachment":{"type":"IMAGE","mediaId":"123"}}이고 글은 선택입니다. ID는 문자열입니다.
 */
public record SendMessagePayload(String conversationId, String clientMessageId, String text, AttachmentPayload attachment) {

    /**
     * @throws BusinessException 400 INVALID_INPUT — id 형식이 틀림 · 첨부 종류가 없음,
     *         400 ATTACHMENT_NOT_SUPPORTED — 사진이 아닌 첨부(장소 · 게시물)
     */
    public SendMessageCommand toCommand(long senderId) {
        return new SendMessageCommand(senderId, PayloadIds.positiveLong(conversationId), uuid(clientMessageId), text,
                attachment == null ? null : attachment.imageMediaId());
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
     * 첨부 하나. 지금은 사진(IMAGE)만 받습니다.
     *
     * @param mediaId 업로드 확인까지 끝난 채팅용(MESSAGE) 사진 id (문자열)
     */
    public record AttachmentPayload(String type, String mediaId) {

        long imageMediaId() {
            if (type == null || type.isBlank()) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            if (!"IMAGE".equals(type)) {
                throw new BusinessException(ConversationErrorCode.ATTACHMENT_NOT_SUPPORTED);
            }
            return PayloadIds.positiveLong(mediaId);
        }
    }
}
