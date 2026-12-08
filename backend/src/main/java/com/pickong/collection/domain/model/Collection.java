package com.pickong.collection.domain.model;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 컬렉션 애그리거트 루트. 제목 · 설명 · 공개 범위 · 핀 · 노출 · 표지 · 가격과 구성 장소(CollectionPlace) 목록.
 * <p>price가 null이면 무료입니다. 표지(coverMediaId)가 없으면 첫 장소의 사진을 보여 줍니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Collection {

    /** 제목 글자 수 상한 (코드 포인트). 화면 입력 maxLength와 같고, DB 컬럼(VARCHAR(50))보다 작음 */
    public static final int MAX_TITLE_LENGTH = 30;
    /** 설명 글자 수 상한 (코드 포인트). 화면 입력 maxLength와 같음 */
    public static final int MAX_DESCRIPTION_LENGTH = 200;
    /** 핀 아이콘 이름 길이 상한. 값 목록은 ERD에 없어 컬럼 길이(VARCHAR(30))만 확인 */
    public static final int MAX_PIN_ICON_LENGTH = 30;

    private Long id;
    private UUID publicId;
    private Long ownerId;
    private String title;
    private String description;
    private Visibility visibility;
    /** 탐색 화면 노출 여부. 새 컬렉션은 true (ERD 기본값) */
    private boolean listed;
    private PinColor pinColor;
    private String pinIcon;
    private Long coverMediaId;
    private Integer price;
    private boolean saleEnabled;
    private OffsetDateTime saleBlockedAt;
    private int placeCount;
    private OffsetDateTime hiddenAt;
    private OffsetDateTime deletedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    @Builder.Default
    private List<CollectionPlace> places = new ArrayList<>();

    /**
     * 새 무료 컬렉션. 장소 · 표지 · 핀 아이콘 없이 만듭니다.
     * 제목 · 설명은 앞뒤 공백을 지우고, 설명이 비면 null로 둡니다.
     *
     * @throws BusinessException 400 NO_TITLE · TITLE_TOO_LONG · DESCRIPTION_TOO_LONG
     */
    public static Collection create(Long ownerId, String title, String description, Visibility visibility,
            PinColor pinColor, OffsetDateTime now) {
        return Collection.builder()
                .publicId(UUID.randomUUID())
                .ownerId(ownerId)
                .title(validTitle(title))
                .description(validDescription(description))
                .visibility(visibility)
                .listed(true)
                .pinColor(pinColor)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    public List<CollectionPlace> getPlaces() {
        return List.copyOf(places);
    }

    public void configureSale(Integer price, boolean enabled, int publicPlaceCount) {
        if (price != null) {
            if (price < 500 || price > 50_000 || price % 100 != 0) {
                throw new BusinessException(CollectionErrorCode.INVALID_COLLECTION_PRICE);
            }
            if (visibility != Visibility.PUBLIC) {
                throw new BusinessException(CollectionErrorCode.PAID_COLLECTION_REQUIRES_PUBLIC);
            }
        }
        if (enabled) {
            if (saleBlockedAt != null) {
                throw new BusinessException(CollectionErrorCode.COLLECTION_SALE_BLOCKED);
            }
            if (price == null) {
                throw new BusinessException(CollectionErrorCode.INVALID_COLLECTION_SALE_STATUS);
            }
            if (publicPlaceCount < 3) {
                throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_READY_FOR_SALE);
            }
        }
        this.price = price;
        this.saleEnabled = enabled;
    }

    public boolean isOwnedBy(Long userId) {
        return ownerId != null && ownerId.equals(userId);
    }

    public boolean isHidden() {
        return hiddenAt != null;
    }

    /**
     * 보낸 값만 바꿉니다. null인 값은 그대로 둡니다.
     * 설명 · 핀 아이콘은 빈 문자열(공백뿐 포함)을 보내면 지웁니다.
     * 확인에 실패하면 아무것도 바뀌지 않습니다.
     *
     * @throws BusinessException 400 COLLECTION_HIDDEN(관리자 숨김) · NO_TITLE · TITLE_TOO_LONG ·
     *         DESCRIPTION_TOO_LONG · PIN_ICON_TOO_LONG
     */
    public void update(Boolean listed, String title, String description, Visibility visibility,
            PinColor pinColor, String pinIcon, OffsetDateTime now) {
        ensureEditable();
        // 1. 모두 확인한 뒤 2. 한꺼번에 바꿈
        String newTitle = title == null ? this.title : validTitle(title);
        String newDescription = description == null ? this.description : validDescription(description);
        String newPinIcon = pinIcon == null ? this.pinIcon : validPinIcon(pinIcon);

        this.title = newTitle;
        this.description = newDescription;
        this.pinIcon = newPinIcon;
        if (listed != null) {
            this.listed = listed;
        }
        if (visibility != null) {
            this.visibility = visibility;
        }
        if (pinColor != null) {
            this.pinColor = pinColor;
        }
        this.updatedAt = now;
    }

    /**
     * 값이나 구성 장소를 바꿀 수 있는지 확인합니다. 관리자가 숨긴 컬렉션은 소유자도 바꿀 수 없습니다 (삭제는 가능).
     *
     * @throws BusinessException 400 COLLECTION_HIDDEN
     */
    public void ensureEditable() {
        if (isHidden()) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_HIDDEN);
        }
    }

    /** 소프트 삭제. 구성 장소(collection_places)와 저장 장소는 지우지 않습니다. 숨김 컬렉션도 지울 수 있습니다. */
    public void delete(OffsetDateTime now) {
        this.saleEnabled = false;
        this.deletedAt = now;
        this.updatedAt = now;
    }

    private static String validPinIcon(String raw) {
        String icon = raw.strip();
        if (icon.isEmpty()) {
            return null;
        }
        if (icon.codePointCount(0, icon.length()) > MAX_PIN_ICON_LENGTH) {
            throw new BusinessException(CollectionErrorCode.PIN_ICON_TOO_LONG);
        }
        return icon;
    }

    private static String validTitle(String raw) {
        String title = raw == null ? "" : raw.strip();
        if (title.isEmpty()) {
            throw new BusinessException(CollectionErrorCode.NO_TITLE);
        }
        if (title.codePointCount(0, title.length()) > MAX_TITLE_LENGTH) {
            throw new BusinessException(CollectionErrorCode.TITLE_TOO_LONG);
        }
        return title;
    }

    private static String validDescription(String raw) {
        String description = raw == null ? "" : raw.strip();
        if (description.isEmpty()) {
            return null;
        }
        if (description.codePointCount(0, description.length()) > MAX_DESCRIPTION_LENGTH) {
            throw new BusinessException(CollectionErrorCode.DESCRIPTION_TOO_LONG);
        }
        return description;
    }
}
