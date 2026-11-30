package com.pickong.conversation.domain.vo;

/**
 * 메시지 첨부 종류 (messages.attachment_type). 메시지 하나에 첨부 1개.
 * 게시물 공유는 아직 400 ATTACHMENT_NOT_SUPPORTED (common 5.9)
 */
public enum AttachmentType {
    /** 비공개 저장소의 채팅 사진 (attachment_media_id → media_files) */
    IMAGE,
    /** 장소 (attachment_place_id → places). 장소가 지워지면 id가 null이 되고 카드는 '찾을 수 없는 장소' (#236) */
    PLACE
}
