package com.pickong.collection.adapter.out.persistence.entity;

import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.Visibility;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * collections 테이블 JPA 엔티티 (V52, ERD와 같은 컬럼).
 * 사용자가 만든 장소 컬렉션을 저장한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "collections")
public class CollectionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "title", nullable = false, length = 50)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** 공개 범위. 값 목록: PUBLIC, FOLLOWERS, PRIVATE */
    @Column(name = "visibility", nullable = false, length = 10)
    private String visibility;

    /** 탐색 화면에 노출 여부. */
    @Column(name = "is_listed", nullable = false)
    private boolean isListed;

    /** 핀 색. PinColor VO. */
    @Column(name = "pin_color", nullable = false, length = 10)
    private String pinColor;

    @Column(name = "pin_icon", length = 30)
    private String pinIcon;

    /** 표지 사진(media_files.id). 없으면 첫 장소 이미지. */
    @Column(name = "cover_media_id")
    private Long coverMediaId;

    /**
     * 가격. NULL = 무료. 500~50,000, 100원 단위.
     * CollectionPrice VO.
     */
    @Column(name = "price")
    private Integer price;

    @Column(name = "sale_enabled", nullable = false)
    private boolean saleEnabled;

    @Column(name = "sale_blocked_at", insertable = false, updatable = false)
    private OffsetDateTime saleBlockedAt;

    /**
     * 담긴 장소 수. 만들 때만 넣고, 그 뒤로는 collection_places를 바꾸는 SQL(CollectionPlacePersistenceAdapter)만 바꿉니다.
     * JPA는 수정 때 모든 컬럼을 UPDATE하므로, 막지 않으면 SQL로 줄인 값을 캐시에 남은 옛 값으로 되돌릴 수 있습니다.
     */
    @Column(name = "place_count", nullable = false, updatable = false)
    private int placeCount;

    /**
     * 내 컬렉션 순서 (#584). 새 컬렉션은 DB 기본값(시퀀스)으로 맨 아래에 붙고, 순서 바꾸기 SQL(CollectionPersistenceAdapter)만 바꿉니다.
     * place_count와 같은 이유로 JPA가 쓰지 않게 막습니다.
     */
    @Column(name = "sort_order", nullable = false, insertable = false, updatable = false)
    private int sortOrder;

    /** 관리자 숨김 처리 일시. */
    @Column(name = "hidden_at")
    private OffsetDateTime hiddenAt;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** 새 컬렉션 저장용. 구성 장소는 collection_places에 따로 저장합니다. */
    public static CollectionJpaEntity from(Collection collection) {
        CollectionJpaEntity entity = new CollectionJpaEntity();
        entity.id = collection.getId();
        entity.publicId = collection.getPublicId();
        entity.ownerId = collection.getOwnerId();
        entity.title = collection.getTitle();
        entity.description = collection.getDescription();
        entity.visibility = collection.getVisibility().name();
        entity.isListed = collection.isListed();
        entity.pinColor = collection.getPinColor().name();
        entity.pinIcon = collection.getPinIcon();
        entity.coverMediaId = collection.getCoverMediaId();
        entity.price = collection.getPrice();
        entity.saleEnabled = collection.isSaleEnabled();
        entity.placeCount = collection.getPlaceCount();
        entity.hiddenAt = collection.getHiddenAt();
        entity.deletedAt = collection.getDeletedAt();
        entity.createdAt = collection.getCreatedAt();
        entity.updatedAt = collection.getUpdatedAt();
        return entity;
    }

    /**
     * 수정 · 삭제 결과 중 바꿀 수 있는 값만 옮깁니다. 소유자 · 장소 수 · 숨김 · 표지처럼
     * 다른 기능(구매 · 장소 추가 · 관리자)이 바꾸는 값은 건드리지 않습니다.
     */
    public void apply(Collection collection) {
        this.title = collection.getTitle();
        this.description = collection.getDescription();
        this.visibility = collection.getVisibility().name();
        this.isListed = collection.isListed();
        this.pinColor = collection.getPinColor().name();
        this.pinIcon = collection.getPinIcon();
        this.price = collection.getPrice();
        this.saleEnabled = collection.isSaleEnabled();
        this.deletedAt = collection.getDeletedAt();
        this.updatedAt = collection.getUpdatedAt();
    }

    /** 구성 장소 없이 컬렉션 값만 옮깁니다. */
    public Collection toDomain() {
        return Collection.builder()
                .id(id)
                .publicId(publicId)
                .ownerId(ownerId)
                .title(title)
                .description(description)
                .visibility(Visibility.valueOf(visibility))
                .listed(isListed)
                .pinColor(PinColor.valueOf(pinColor))
                .pinIcon(pinIcon)
                .coverMediaId(coverMediaId)
                .price(price)
                .saleEnabled(saleEnabled)
                .saleBlockedAt(saleBlockedAt)
                .placeCount(placeCount)
                .hiddenAt(hiddenAt)
                .deletedAt(deletedAt)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }
}
