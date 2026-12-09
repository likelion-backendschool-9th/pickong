package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.AddCollectionPlacesCommand;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CreateCollectionCommand;
import com.pickong.collection.application.dto.ReorderCollectionPlacesCommand;
import com.pickong.collection.application.dto.ReorderCollectionsCommand;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.dto.UpdateCollectionCommand;

/**
 * 컬렉션 변경 유스케이스.
 * (blueprint 3장: POST /collections → create, PUT · DELETE /collections/{collectionId} → update · delete,
 * POST /collections/{collectionId}/items → addPlaces, PUT /collections/{collectionId}/items/reorder → reorderPlaces,
 * PUT /collections/reorder → reorderCollections.
 * 장소 빼기는 update의 removePlaceIds)
 */
public interface CollectionCommandUseCase {

    /**
     * 빈 무료 컬렉션 또는 유료 초안을 만듭니다. 공개 범위를 정하지 않으면 비공개, 핀 색을 정하지 않으면 GREEN입니다 (ERD 기본값). 탐색 노출(is_listed)은 켜 둡니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 NO_TITLE · TITLE_TOO_LONG · DESCRIPTION_TOO_LONG ·
     *         INVALID_VISIBILITY · INVALID_PIN_COLOR · INVALID_COLLECTION_PRICE
     */
    CollectionResult create(CreateCollectionCommand command);

    /**
     * 노출 여부 · 제목 · 설명 · 공개 범위 · 핀 색 · 핀 아이콘 중 보낸 것만 바꾸고, removePlaceIds의 장소를 컬렉션에서 뺍니다
     * (저장 장소는 남김, 담기지 않은 장소는 건너뜀). 값 확인에 실패하면 장소도 빼지 않습니다. 버전 스냅샷은 만들지 않습니다(#290).
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND(없음 · 삭제 · 볼 수 없음) ·
     *         403 COLLECTION_NOT_OWNER(볼 수 있지만 남의 것) · 400 COLLECTION_HIDDEN · 생성과 같은 입력 오류 ·
     *         PIN_ICON_TOO_LONG · INVALID_COLLECTION_PRICE
     */
    CollectionResult update(UpdateCollectionCommand command);

    /**
     * 컬렉션을 소프트 삭제합니다. 담긴 장소(collection_places)와 저장 장소는 지우지 않습니다. 관리자 숨김 컬렉션도 지울 수 있습니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND(없음 · 이미 삭제 · 볼 수 없음) ·
     *         403 COLLECTION_NOT_OWNER
     */
    void delete(long userId, String collectionId);

    /**
     * 탈퇴 회원 익명화 때 그 회원의 컬렉션을 모두 {@link #delete}와 같이 소프트 삭제하고 판매를 멈춥니다 (#357).
     * 컬렉션 행은 남아 구매 · 버전 기록이 그대로이고, 구매자는 산 버전(스냅샷)을 계속 봅니다.
     * 이미 지운 컬렉션은 건너뛰고, 없으면 아무것도 하지 않습니다.
     */
    void deleteAllOf(long userId);

    /**
     * 내 지도에 저장한 장소를 컬렉션 맨 뒤에 보낸 순서대로 담습니다. 이미 담긴 장소는 건너뜁니다.
     * 하나라도 저장하지 않은 장소가 있으면 아무것도 담지 않습니다. 버전 스냅샷은 만들지 않습니다(#290).
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND · 403 COLLECTION_NOT_OWNER ·
     *         400 COLLECTION_HIDDEN · NO_PLACE_SELECTED · TOO_MANY_PLACES · PLACE_NOT_SAVED
     */
    CollectionResult addPlaces(AddCollectionPlacesCommand command);

    /**
     * 장소 순서를 한 번에 바꿉니다. 보낸 장소를 보낸 순서대로 앞에 두고, 보내지 않은 장소(화면에 안 보이는 장소 포함)는
     * 기존 순서대로 뒤에 붙입니다. 컬렉션에 없는 장소 · 형식이 틀린 id · 중복은 건너뜁니다.
     * 유료 컬렉션은 앞 2곳이 미리보기라 미리보기 장소도 바뀝니다. 버전 스냅샷은 만들지 않습니다(#290).
     *
     * @throws com.pickong.common.error.BusinessException 404 COLLECTION_NOT_FOUND · 403 COLLECTION_NOT_OWNER ·
     *         400 COLLECTION_HIDDEN · NO_PLACE_SELECTED
     */
    CollectionResult reorderPlaces(ReorderCollectionPlacesCommand command);

    /**
     * 내 컬렉션 순서를 한 번에 바꿉니다 (#584). 내 컬렉션 목록 · 프로필 컬렉션 탭이 이 순서로 보입니다.
     * 보낸 컬렉션을 보낸 순서대로 앞에 두고, 보내지 않은 컬렉션(목록에 안 보여 보통 요청에 없는 관리자 숨김 컬렉션 포함)은 기존 순서대로 뒤에 붙입니다.
     * 내 것이 아닌 컬렉션 · 삭제된 컬렉션 · 형식이 틀린 id · 중복은 건너뜁니다. 새로 만든 컬렉션은 맨 아래에 붙습니다.
     *
     * @return 새 순서의 내 컬렉션 목록 (GET /collections와 같음)
     * @throws com.pickong.common.error.BusinessException 400 NO_COLLECTION_SELECTED
     */
    UserCollectionsResult reorderCollections(ReorderCollectionsCommand command);
}
