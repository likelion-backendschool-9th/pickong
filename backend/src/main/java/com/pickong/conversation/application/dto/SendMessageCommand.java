package com.pickong.conversation.application.dto;

import java.util.UUID;

/**
 * 메시지 보내기 (STOMP /app/dm.send).
 *
 * @param clientMessageId 프론트가 메시지마다 만드는 UUID. 다시 보낼 때도 같은 값
 * @param imageMediaId    붙일 채팅 사진(media_files.id, 업로드 확인까지 끝난 MESSAGE 용도). 없으면 null
 */
public record SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text, Long imageMediaId) {

    /** 사진 없는 메시지 */
    public SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text) {
        this(senderId, conversationId, clientMessageId, text, null);
    }
}
