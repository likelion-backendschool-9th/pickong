package com.pickong.conversation.domain.vo;

/**
 * 메시지에 붙이는 첨부 하나 (메시지당 1개). 보낼 때만 씁니다.
 *
 * @param type     IMAGE(채팅 사진) · PLACE(장소)
 * @param targetId 사진이면 media_files.id, 장소면 places.id, 게시물이면 feeds.id (내부 id). 쓸 수 있는지는 서비스가 먼저 확인합니다
 */
public record MessageAttachment(AttachmentType type, long targetId) {

    public MessageAttachment {
        if (type == null) {
            throw new IllegalArgumentException("첨부 종류가 없습니다");
        }
    }

    public static MessageAttachment image(long mediaId) {
        return new MessageAttachment(AttachmentType.IMAGE, mediaId);
    }

    public static MessageAttachment place(long placeId) {
        return new MessageAttachment(AttachmentType.PLACE, placeId);
    }

    public static MessageAttachment post(long feedId) {
        return new MessageAttachment(AttachmentType.POST, feedId);
    }
}
