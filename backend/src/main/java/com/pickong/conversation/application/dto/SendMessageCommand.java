package com.pickong.conversation.application.dto;

import java.util.UUID;
import java.util.stream.Stream;

/**
 * 메시지 보내기 (STOMP /app/dm.send). 첨부는 사진 · 장소 · 게시물 중 하나만.
 *
 * @param clientMessageId 프론트가 메시지마다 만드는 UUID. 다시 보낼 때도 같은 값
 * @param imageMediaId    붙일 채팅 사진(media_files.id, 업로드 확인까지 끝난 MESSAGE 용도). 없으면 null
 * @param placeId         붙일 장소의 공개 id(places.public_id). 없으면 null
 * @param postId          붙일 게시물의 공개 id(feeds.public_id, 게시물 API가 쓰는 id와 같음, #200). 없으면 null
 */
public record SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text, Long imageMediaId,
                                 UUID placeId, UUID postId) {

    public SendMessageCommand {
        if (Stream.of(imageMediaId, placeId, postId).filter(v -> v != null).count() > 1) {
            throw new IllegalArgumentException("첨부는 하나만 붙일 수 있습니다");
        }
    }

    /** 첨부 없는 메시지 */
    public SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text) {
        this(senderId, conversationId, clientMessageId, text, null, null, null);
    }

    /** 사진 메시지 (사진이 없으면 null) */
    public SendMessageCommand(long senderId, long conversationId, UUID clientMessageId, String text, Long imageMediaId) {
        this(senderId, conversationId, clientMessageId, text, imageMediaId, null, null);
    }

    /** 장소 메시지 */
    public static SendMessageCommand withPlace(long senderId, long conversationId, UUID clientMessageId, String text,
                                               UUID placeId) {
        return new SendMessageCommand(senderId, conversationId, clientMessageId, text, null, placeId, null);
    }

    /** 게시물 공유 메시지 */
    public static SendMessageCommand withPost(long senderId, long conversationId, UUID clientMessageId, String text,
                                              UUID postId) {
        return new SendMessageCommand(senderId, conversationId, clientMessageId, text, null, null, postId);
    }

    public boolean hasAttachment() {
        return imageMediaId != null || placeId != null || postId != null;
    }
}
