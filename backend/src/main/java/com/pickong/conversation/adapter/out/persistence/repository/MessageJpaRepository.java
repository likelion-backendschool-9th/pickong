package com.pickong.conversation.adapter.out.persistence.repository;

import com.pickong.conversation.adapter.out.persistence.entity.MessageJpaEntity;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** "볼 수 있는 메시지" = 지우지 않았고 참여 시각(visibleFrom, 1:1만) 이후에 보낸 메시지. 그룹은 처음부터(…FromStart) */
public interface MessageJpaRepository extends JpaRepository<MessageJpaEntity, Long> {

    /** 이 회원에게 숨긴 메시지(message_hidden_users, 보낼 때 차단 사이였음, #256)는 빼고 셈. 숨긴 테이블은 엔티티가 없어 SQL로 씀 */
    String NOT_HIDDEN = " AND NOT EXISTS (SELECT 1 FROM message_hidden_users h WHERE h.message_id = m.id AND h.user_id = :viewerId)";

    @Query(nativeQuery = true, value = "SELECT max(m.id) FROM messages m WHERE m.conversation_id = :conversationId "
            + "AND m.deleted_at IS NULL AND m.created_at >= :visibleFrom" + NOT_HIDDEN)
    Optional<Long> findLatestVisibleId(@Param("conversationId") long conversationId,
                                       @Param("visibleFrom") OffsetDateTime visibleFrom, @Param("viewerId") long viewerId);

    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM messages m WHERE m.id = :id "
            + "AND m.conversation_id = :conversationId AND m.deleted_at IS NULL AND m.created_at >= :visibleFrom" + NOT_HIDDEN + ")")
    boolean existsVisible(@Param("conversationId") long conversationId, @Param("id") long id,
                          @Param("visibleFrom") OffsetDateTime visibleFrom, @Param("viewerId") long viewerId);

    @Query(nativeQuery = true, value = "SELECT max(m.id) FROM messages m WHERE m.conversation_id = :conversationId "
            + "AND m.deleted_at IS NULL" + NOT_HIDDEN)
    Optional<Long> findLatestIdFromStart(@Param("conversationId") long conversationId, @Param("viewerId") long viewerId);

    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM messages m WHERE m.id = :id "
            + "AND m.conversation_id = :conversationId AND m.deleted_at IS NULL" + NOT_HIDDEN + ")")
    boolean existsFromStart(@Param("conversationId") long conversationId, @Param("id") long id,
                            @Param("viewerId") long viewerId);

    /** 대화방의 마지막 메시지 id (숨김과 관계없이, 지운 메시지 제외). 그룹에 들어오는 사람의 읽음 위치용 */
    @Query(nativeQuery = true, value = "SELECT max(m.id) FROM messages m WHERE m.conversation_id = :conversationId "
            + "AND m.deleted_at IS NULL")
    Optional<Long> findLatestId(@Param("conversationId") long conversationId);

    /** 이 메시지를 이 회원에게 숨김 (#256). 같은 행이 이미 있으면 그대로 */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO message_hidden_users (message_id, user_id) VALUES (:messageId, :userId) "
            + "ON CONFLICT DO NOTHING")
    void hideFrom(@Param("messageId") long messageId, @Param("userId") long userId);

    Optional<MessageJpaEntity> findBySenderIdAndClientMessageId(Long senderId, UUID clientMessageId);

    boolean existsByAttachmentMediaId(Long attachmentMediaId);
}
