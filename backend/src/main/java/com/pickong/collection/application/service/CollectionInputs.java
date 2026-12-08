package com.pickong.collection.application.service;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 요청 문자열을 컬렉션 값으로 바꿉니다 (만들기 · 수정 · 상세 공통). */
final class CollectionInputs {

    private CollectionInputs() {
    }

    /**
     * 공개 범위. null이면 null을 그대로 돌려줍니다 (기본값은 부르는 쪽이 정함).
     *
     * @throws BusinessException 400 INVALID_VISIBILITY — 목록에 없는 값
     */
    static Visibility visibilityOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Visibility.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CollectionErrorCode.INVALID_VISIBILITY);
        }
    }

    /**
     * 경로의 컬렉션 공개 id. 형식이 틀리면 없는 컬렉션과 같게 404입니다 (게시물 상세와 같은 방식).
     *
     * @throws BusinessException 404 COLLECTION_NOT_FOUND
     */
    static UUID publicId(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }
    }

    /**
     * 컬렉션에서 뺄 장소 공개 id. 중복은 한 번만 남기고, 형식이 틀린 값은 컬렉션에 없는 장소와 같게 버립니다
     * (없는 장소를 빼는 것은 오류가 아님). null이면 빈 집합입니다.
     */
    /** 컬렉션 공개 id (#584). 장소 id와 같이 형식이 틀린 값 · 중복은 건너뜁니다 */
    static Set<UUID> collectionPublicIds(List<String> raw) {
        return placePublicIds(raw);
    }

    static Set<UUID> placePublicIds(List<String> raw) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (raw == null) {
            return ids;
        }
        for (String value : raw) {
            try {
                ids.add(UUID.fromString(value));
            } catch (IllegalArgumentException | NullPointerException e) {
                // 컬렉션에 없는 장소로 보고 건너뜀
            }
        }
        return ids;
    }

    /**
     * 컬렉션에 담을 장소 공개 id. 보낸 순서를 지키며 중복은 한 번만 남깁니다. null이면 빈 집합입니다.
     * 빼기와 달리 형식이 틀린 값은 건너뛰지 않고 거절합니다 (저장했을 수 없는 장소라 담을 수 없음).
     *
     * @throws BusinessException 400 PLACE_NOT_SAVED — 형식이 틀린 값
     */
    static Set<UUID> savedPlacePublicIds(List<String> raw) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (raw == null) {
            return ids;
        }
        for (String value : raw) {
            try {
                ids.add(UUID.fromString(value));
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new BusinessException(CollectionErrorCode.PLACE_NOT_SAVED);
            }
        }
        return ids;
    }
}
