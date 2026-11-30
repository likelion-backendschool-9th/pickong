package com.pickong.conversation.application.dto;

import java.util.UUID;

/**
 * 메시지 보내기 (STOMP /app/dm.send). 첨부는 사진과 장소 중 하나만.
 *
 * @param clientMessageId 프론트가 메시지마다 만드는 UUID. 다시 보낼 때도 같은 값
 * @param imageMediaId    붙일 채팅 사진(media_files.id, 업로드 확인까지 끝난 MESSAGE 용도). 없으면 null
 * @param placeId         붙일 장소의 공개 id(places.public_id). 없으면 null
 */
public record SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text, Long imageMediaId,
                                 UUID placeId) {

    public SendMessageCommand {
        if (imageMediaId != null && placeId != null) {
            throw new IllegalArgumentException("첨부는 하나만 붙일 수 있습니다");
        }
    }

    /** 첨부 없는 메시지 */
    public SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text) {
        this(senderId, conversationId, clientMessageId, text, null, null);
    }

    /** 사진 메시지 (사진이 없으면 null) */
    public SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text, Long imageMediaId) {
        this(senderId, conversationId, clientMessageId, text, imageMediaId, null);
    }

    /** 장소 메시지 */
    public static SendMessageCommand withPlace(long senderId, long conversationId, UUID clientMessageId, String text,
                                               UUID placeId) {
        return new SendMessageCommand(senderId, conversationId, clientMessageId, text, null, placeId);
    }

    public boolean hasAttachment() {
        return imageMediaId != null || placeId != null;
    }
}
