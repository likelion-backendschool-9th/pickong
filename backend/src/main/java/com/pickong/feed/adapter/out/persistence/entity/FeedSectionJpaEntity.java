package com.pickong.feed.adapter.out.persistence.entity;

import com.pickong.feed.domain.model.FeedSection;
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

/** feed_sections 테이블 JPA 엔티티 (V44, #308). 게시물의 장소 카드 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "feed_sections")
public class FeedSectionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "feed_id", nullable = false)
    private Long feedId;

    /** 카드의 장소 (places.id). 장소를 안 붙였으면 null */
    @Column(name = "place_id")
    private Long placeId;

    /** 카드 본문. 본문 나누기를 껐으면 null */
    @Column(name = "content")
    private String content;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** 카드는 게시물 저장 때마다 지우고 다시 넣으므로 id를 넘기지 않음 (사진과 같음) */
    public static FeedSectionJpaEntity of(Long feedId, FeedSection section) {
        FeedSectionJpaEntity entity = new FeedSectionJpaEntity();
        entity.feedId = feedId;
        entity.placeId = section.getPlaceId();
        entity.content = section.getContent();
        entity.sortOrder = section.getSortOrder();
        entity.createdAt = OffsetDateTime.now();
        return entity;
    }

    public FeedSection toDomain() {
        return FeedSection.builder().id(id).sortOrder(sortOrder).placeId(placeId).content(content).build();
    }
}
