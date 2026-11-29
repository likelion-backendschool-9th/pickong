package com.pickong.conversation.domain.vo;

/**
 * 메시지 첨부 종류 (messages.attachment_type). 메시지 하나에 첨부 1개.
 * 지금은 사진만 받습니다. 장소 · 게시물은 400 ATTACHMENT_NOT_SUPPORTED (common 5.9)
 */
public enum AttachmentType {
    /** 비공개 저장소의 채팅 사진 (attachment_media_id → media_files) */
    IMAGE
}
