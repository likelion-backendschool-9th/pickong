package com.pickong.conversation.domain.vo;

/**
 * 메시지 첨부 종류 (messages.attachment_type). 메시지 하나에 첨부 1개.
 * 사진 · 장소 · 게시물 (common 5.9)
 */
public enum AttachmentType {
    /** 비공개 저장소의 채팅 사진 (attachment_media_id → media_files) */
    IMAGE,
    /** 장소 (attachment_place_id → places). 장소가 지워지면 id가 null이 되고 카드는 '찾을 수 없는 장소' (#236) */
    PLACE,
    /** 게시물 공유 (attachment_feed_id → feeds). 카드는 보는 사람의 권한으로, 볼 수 없으면 작성자만 (#241) */
    POST
}
