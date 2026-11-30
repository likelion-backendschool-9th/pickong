package com.pickong.conversation.application.dto;

import java.util.Set;
import java.util.UUID;

/**
 * 저장된 메시지를 실시간으로 보낼 때 쓰는 값. 받는 사람마다 isMine이 달라서 보낸 사람의 내부 id를 함께 둡니다
 * (내부 id는 응답으로 내보내지 않음).
 *
 * @param message 보낸 사람 기준(mine = true)의 메시지
 */
public record SentMessage(MessageResult message, long senderId, UUID clientMessageId, Set<Long> postViewers) {

    public SentMessage {
        postViewers = postViewers == null ? null : Set.copyOf(postViewers);
    }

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

    /** 게시물을 볼 수 있는 받는 사람(회원 내부 id)을 정한 메시지 */
    public SentMessage withPostViewers(Set<Long> viewers) {
        return new SentMessage(message, senderId, clientMessageId, viewers);
    }

    /**
     * 그 회원이 받을 메시지. 게시물 첨부인데 볼 수 없는 사람이면 게시물 카드에서 사진 · 본문을 뺍니다(작성자만).
     * 볼 수 있는 사람을 정하지 않았으면(postViewers null) 그대로입니다.
     */
    public MessageResult messageFor(long userId) {
        return postViewers == null || postViewers.contains(userId) ? message : message.withPostHidden();
    }
}
