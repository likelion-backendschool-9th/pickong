package com.pickong.conversation.application.dto;

import java.util.UUID;

/**
 * 저장된 메시지를 실시간으로 보낼 때 쓰는 값. 받는 사람마다 isMine이 달라서 보낸 사람의 내부 id를 함께 둡니다
 * (내부 id는 응답으로 내보내지 않음).
 *
 * @param message 보낸 사람 기준(mine = true)의 메시지
 */
public record SentMessage(MessageResult message, long senderId, UUID clientMessageId, PostViewers postViewers) {

    public SentMessage(MessageResult message, long senderId, UUID clientMessageId) {
        this(message, senderId, clientMessageId, null);
    }

    public long id() {
        return message.id();
    }

    /** 게시물 첨부면 그 게시물의 id, 아니면 null */
    public Long sharedFeedId() {
        return message.post() == null ? null : message.post().feedId();
    }

    /** 받는 사람마다 게시물을 어떻게 보는지 정한 메시지 */
    public SentMessage withPostViewers(PostViewers viewers) {
        return new SentMessage(message, senderId, clientMessageId, viewers);
    }

    /**
     * 그 회원이 받을 메시지. 게시물 첨부인데 볼 수 없는 사람이면 게시물 카드에서 사진 · 첫 줄을 빼고(작성자만),
     * 작성자와 차단 사이면 작성자도 뺍니다. 정하지 않았으면(postViewers null) 그대로입니다.
     */
    public MessageResult messageFor(long userId) {
        if (postViewers == null || postViewers.readers().contains(userId)) {
            return message;
        }
        return postViewers.blocked().contains(userId) ? message.withPostBlocked() : message.withPostHidden();
    }
}
