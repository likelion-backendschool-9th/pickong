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
