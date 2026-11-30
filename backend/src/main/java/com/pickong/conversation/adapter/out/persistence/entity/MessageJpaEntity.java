package com.pickong.conversation.adapter.out.persistence.entity;

import com.pickong.conversation.domain.model.Message;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * messages 테이블 JPA 엔티티.
 * 대화방 메시지를 저장한다. TEXT는 content(사진이 있으면 선택), SYSTEM(그룹 안내)은 system_payload(JSON)를 쓴다.
 * 첨부는 attachment_type + 사진 attachment_media_id (V28) · 장소 attachment_place_id (V34) · 게시물 attachment_feed_id (V35).
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "messages")
public class MessageJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    /** 프론트가 메시지마다 만드는 UUID. UNIQUE(sender_id, client_message_id) */
    @Column(name = "client_message_id", nullable = false)
    private UUID clientMessageId;

    /** TEXT | SYSTEM */
    @Column(name = "type", nullable = false, length = 20)
    private String type;

    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    /** SYSTEM의 안내 내용 (SystemEvent JSON) */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "system_payload", columnDefinition = "jsonb")
    private String systemPayload;

    /** 첨부 종류: IMAGE · PLACE · POST. 없으면 null */
    @Column(name = "attachment_type", length = 20)
    private String attachmentType;

    /** 사진 첨부의 media_files.id. UNIQUE (사진 한 장은 메시지 하나에만) */
    @Column(name = "attachment_media_id")
    private Long attachmentMediaId;

    /** 장소 첨부의 places.id. 장소가 지워지면 DB가 null로 바꿈 (ON DELETE SET NULL) */
    @Column(name = "attachment_place_id")
    private Long attachmentPlaceId;

    /** 게시물 첨부의 feeds.id. 게시물이 지워지면 DB가 null로 바꿈 (ON DELETE SET NULL) */
    @Column(name = "attachment_feed_id")
    private Long attachmentFeedId;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 새 메시지 행 (id는 저장할 때 DB가 채움)
     *
     * @param systemPayload SYSTEM이면 안내 내용 JSON, TEXT면 null
     */
    public static MessageJpaEntity from(Message message, String systemPayload) {
        MessageJpaEntity entity = new MessageJpaEntity();
        entity.conversationId = message.getConversationId();
        entity.senderId = message.getSenderId();
        entity.clientMessageId = message.getClientMessageId();
        entity.type = message.getType().name();
        entity.content = message.getContent();
        entity.systemPayload = systemPayload;
        entity.attachmentType = message.getAttachmentType() == null ? null : message.getAttachmentType().name();
        entity.attachmentMediaId = message.getAttachmentMediaId();
        entity.attachmentPlaceId = message.getAttachmentPlaceId();
        entity.attachmentFeedId = message.getAttachmentFeedId();
        entity.createdAt = message.getCreatedAt();
        return entity;
    }
}
