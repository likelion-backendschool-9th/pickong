package com.pickong.conversation.application.dto;

import com.pickong.conversation.domain.vo.AttachmentType;
import com.pickong.conversation.domain.vo.MessageType;
import com.pickong.conversation.domain.vo.SystemEvent;
import java.time.OffsetDateTime;

/**
 * 메시지 한 건.
 *
 * @param sender     보낸 사람 (SYSTEM이면 그 일을 한 사람). 응답에는 공개 id를 씁니다
 * @param mine       조회한 회원이 보낸 메시지인지
 * @param text       TEXT의 본문(사진만 보냈으면 null). SYSTEM이면 null
 * @param system     SYSTEM의 안내 내용. TEXT면 null
 * @param attachment 첨부 종류. 없으면 null (사진은 저장소 주소가 아니라 {@link #imagePath()}로 보여 줌)
 * @param place      장소 첨부의 카드. 장소 첨부가 아니거나, 장소가 지워졌거나 공개가 아니면 null
 * @param post       게시물 첨부의 카드(보는 사람 기준). 게시물 첨부가 아니거나 게시물이 실제로 지워졌으면 null
 */
public record MessageResult(long id, long conversationId, ConversationPartner sender, boolean mine, MessageType type,
                            String text, SystemEvent system, OffsetDateTime createdAt, AttachmentType attachment,
                            SharedPlace place, SharedPost post) {

    /** 첨부 없는 메시지 */
    public MessageResult(long id, long conversationId, ConversationPartner sender, boolean mine, MessageType type,
                         String text, SystemEvent system, OffsetDateTime createdAt) {
        this(id, conversationId, sender, mine, type, text, system, createdAt, null, null, null);
    }

    /** 장소가 아닌 첨부(사진) 또는 첨부 없음 */
    public MessageResult(long id, long conversationId, ConversationPartner sender, boolean mine, MessageType type,
                         String text, SystemEvent system, OffsetDateTime createdAt, AttachmentType attachment) {
        this(id, conversationId, sender, mine, type, text, system, createdAt, attachment, null, null);
    }

    /** 받는 사람마다 isMine이 달라서 실시간 전달 때 바꿔 씁니다. */
    public MessageResult withMine(boolean value) {
        return new MessageResult(id, conversationId, sender, value, type, text, system, createdAt, attachment, place, post);
    }

    /** 게시물을 볼 수 없는 사람에게 보낼 메시지: 게시물 카드에서 사진 · 본문을 빼고 작성자만 남김 */
    public MessageResult withPostHidden() {
        return post == null ? this : withPost(post.hidden());
    }

    /** 게시물 작성자와 차단 사이인 사람이 받을 메시지 (게시물 카드에 작성자도 없음) */
    public MessageResult withPostBlocked() {
        return post == null ? this : withPost(SharedPost.blocked(post.feedId(), post.publicId()));
    }

    private MessageResult withPost(SharedPost changed) {
        return new MessageResult(id, conversationId, sender, mine, type, text, system, createdAt, attachment, place,
                changed);
    }

    /**
     * 사진을 여는 우리 API 주소 (common 5.10). 바뀌지 않는 주소라 내역 · 이벤트 · 미리보기가 만료되지 않고,
     * 열 때마다 서버가 볼 수 있는지 확인한 뒤 서명된 저장소 주소로 302 리다이렉트합니다. 앞부분 /api/v1은 서블릿 경로입니다.
     *
     * @return 사진이 없으면 null
     */
    public String imagePath() {
        return attachment == AttachmentType.IMAGE
                ? "/api/v1/conversations/" + conversationId + "/messages/" + id + "/image"
                : null;
    }
}
