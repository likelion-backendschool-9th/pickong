package com.pickong.feed.adapter.out.persistence.entity;

import com.pickong.feed.domain.model.FeedNote;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * feed_notes 테이블 JPA 엔티티 (V46, #308). 게시물의 포스트잇 항목을 저장함
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "feed_notes")
public class FeedNoteJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "feed_id", nullable = false)
    private Long feedId;

    /** 사진과 같은 항목 순서 번호 */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "place_id")
    private Long placeId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** 포스트잇 목록은 게시물 저장 때마다 지우고 다시 넣으므로 id를 넘기지 않음 */
    public static FeedNoteJpaEntity of(Long feedId, FeedNote note) {
        FeedNoteJpaEntity entity = new FeedNoteJpaEntity();
        entity.feedId = feedId;
        entity.sortOrder = note.getSortOrder();
        entity.placeId = note.getPlaceId();
        entity.content = note.getContent();
        entity.createdAt = OffsetDateTime.now();
        return entity;
    }

    public FeedNote toDomain() {
        return FeedNote.builder().id(id).sortOrder(sortOrder).placeId(placeId).content(content).build();
    }
}
