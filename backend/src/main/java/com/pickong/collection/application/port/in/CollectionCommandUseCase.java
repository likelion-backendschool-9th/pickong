package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CreateCollectionCommand;

/**
 * 컬렉션 변경 유스케이스.
 * (blueprint 3장: POST /collections → create. 수정 · 삭제 · 장소 추가 · 순서는 아직 없습니다)
 */
public interface CollectionCommandUseCase {

    /**
     * 빈 무료 컬렉션을 만듭니다. 공개 범위를 정하지 않으면 비공개, 핀 색을 정하지 않으면 GREEN입니다 (ERD 기본값). 탐색 노출(is_listed)은 켜 둡니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 NO_TITLE · TITLE_TOO_LONG · DESCRIPTION_TOO_LONG ·
     *         INVALID_VISIBILITY · INVALID_PIN_COLOR · PAID_COLLECTION_NOT_SUPPORTED
     */
    CollectionResult create(CreateCollectionCommand command);
}
