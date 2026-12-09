package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.request.AddCollectionPlacesRequest;
import com.pickong.collection.adapter.in.web.request.CreateCollectionRequest;
import com.pickong.collection.adapter.in.web.request.RateCollectionRequest;
import com.pickong.collection.adapter.in.web.request.ReorderCollectionPlacesRequest;
import com.pickong.collection.adapter.in.web.request.ReorderCollectionsRequest;
import com.pickong.collection.adapter.in.web.request.UpdateCollectionRequest;
import com.pickong.collection.adapter.in.web.response.CollectionDetailResponse;
import com.pickong.collection.adapter.in.web.response.CollectionRatingResponse;
import com.pickong.collection.adapter.in.web.response.CollectionResponse;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.application.port.in.CollectionQueryUseCase;
import com.pickong.collection.application.port.in.CollectionRatingUseCase;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 컬렉션 목록 · 만들기 · 상세 · 수정 · 삭제.
 * 상세(GET /collections/{collectionId})만 공유 링크라 로그인 없이 열 수 있고(SecurityConfig), 나머지는 로그인이 필요합니다.
 * 쓰기(POST · PUT · DELETE)는 CSRF 헤더도 필요합니다.
 */
@RestController
public class CollectionController {

    private final CollectionQueryUseCase collectionQueryUseCase;
    private final CollectionCommandUseCase collectionCommandUseCase;
    private final CollectionRatingUseCase collectionRatingUseCase;

    public CollectionController(CollectionQueryUseCase collectionQueryUseCase,
            CollectionCommandUseCase collectionCommandUseCase, CollectionRatingUseCase collectionRatingUseCase) {
        this.collectionQueryUseCase = collectionQueryUseCase;
        this.collectionCommandUseCase = collectionCommandUseCase;
        this.collectionRatingUseCase = collectionRatingUseCase;
    }

    /**
     * PUT /api/v1/collections/{collectionId}/rating — 유료 컬렉션 별점. 환불되지 않은 구매가 있어야 하고, 한 사람당 하나.
     * 다시 보내면 점수를 바꿉니다. 지우기 API는 없고, 환불이 끝나면 그 점수는 빠집니다.
     * <ul>
     *   <li>400 INVALID_RATING — 1~5 정수가 아님</li>
     *   <li>400 RATING_PAID_ONLY — 무료 컬렉션</li>
     *   <li>403 RATING_REQUIRES_PURCHASE — 구매를 유지하지 않음</li>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 숨김인데 구매하지 않음</li>
     * </ul>
     */
    @PutMapping("/collections/{collectionId}/rating")
    public CollectionRatingResponse rate(@CurrentUser LoginUser user, @PathVariable String collectionId,
            @RequestBody RateCollectionRequest request) {
        return CollectionRatingResponse.from(collectionRatingUseCase.rate(user.userId(), collectionId,
                request == null ? null : request.score()));
    }

    /** GET /api/v1/collections — 내가 만든 컬렉션. 공개 범위와 관계없이 모두, 내가 정한 순서(새 컬렉션은 맨 아래, #584). 프론트 CollectionDto 배열 */
    @GetMapping("/collections")
    public List<CollectionResponse> myCollections(@CurrentUser LoginUser user) {
        UserCollectionsResult result = collectionQueryUseCase.myCollections(user.userId());
        return result.collections().stream()
                .map(c -> CollectionResponse.of(c, result.owner(), result.mine()))
                .toList();
    }

    /**
     * POST /api/v1/collections — 빈 컬렉션을 만들고 201로 CollectionDto를 돌려줍니다.
     * <ul>
     *   <li>400 NO_TITLE · TITLE_TOO_LONG — 이름이 없거나 30자 초과</li>
     *   <li>400 DESCRIPTION_TOO_LONG — 설명 200자 초과</li>
     *   <li>400 INVALID_VISIBILITY · INVALID_PIN_COLOR — 모르는 값</li>
     *   <li>400 INVALID_COLLECTION_PRICE — 유효하지 않은 유료 가격</li>
     * </ul>
     */
    @PostMapping("/collections")
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionResponse create(@CurrentUser LoginUser user, @RequestBody CreateCollectionRequest request) {
        CollectionResult result = collectionCommandUseCase.create(request.toCommand(user.userId()));
        return CollectionResponse.of(result.collection(), result.owner(), result.mine());
    }

    /**
     * GET /api/v1/collections/{collectionId} — 컬렉션 상세. 프론트 CollectionDetailDto.
     * 비로그인은 전체 공개만 볼 수 있습니다. 유료이고 구매하지 않았으면 앞 2곳만 보여 주고 나머지는 lockedPlaceCount로 알려 줍니다.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 형식이 틀린 id · 공개 범위 밖 · 차단 사이 · 관리자 숨김(소유자 제외)</li>
     * </ul>
     */
    @GetMapping("/collections/{collectionId}")
    public CollectionDetailResponse detail(@CurrentUser(required = false) LoginUser viewer,
            @PathVariable String collectionId) {
        Long viewerId = viewer == null ? null : viewer.userId();
        return CollectionDetailResponse.from(collectionQueryUseCase.getDetail(viewerId, collectionId));
    }

    /**
     * PUT /api/v1/collections/{collectionId} — 노출 여부 · 제목 · 설명 · 공개 범위 · 핀 색 · 핀 아이콘 수정과
     * 장소 빼기(removePlaceIds, 저장 장소는 남김), 200 CollectionDto.
     * 여러 항목을 함께 바꾸므로 PUT이고, 보내지 않은(null) 항목은 그대로 둡니다.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 볼 수 없음</li>
     *   <li>403 COLLECTION_NOT_OWNER — 볼 수 있지만 내 것이 아님</li>
     *   <li>400 COLLECTION_HIDDEN — 관리자가 숨김</li>
     *   <li>400 NO_TITLE · TITLE_TOO_LONG · DESCRIPTION_TOO_LONG · INVALID_VISIBILITY · INVALID_PIN_COLOR · PIN_ICON_TOO_LONG</li>
     *   <li>400 INVALID_COLLECTION_PRICE — 유효하지 않은 유료 가격</li>
     * </ul>
     */
    @PutMapping("/collections/{collectionId}")
    public CollectionResponse update(@CurrentUser LoginUser user, @PathVariable String collectionId,
            @RequestBody UpdateCollectionRequest request) {
        CollectionResult result = collectionCommandUseCase.update(request.toCommand(user.userId(), collectionId));
        return CollectionResponse.of(result.collection(), result.owner(), result.mine());
    }

    /**
     * DELETE /api/v1/collections/{collectionId} — 컬렉션만 지우고(소프트 삭제) 담긴 장소 · 저장 장소는 남깁니다, 204.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 이미 삭제 · 볼 수 없음</li>
     *   <li>403 COLLECTION_NOT_OWNER — 볼 수 있지만 내 것이 아님</li>
     * </ul>
     */
    @DeleteMapping("/collections/{collectionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser LoginUser user, @PathVariable String collectionId) {
        collectionCommandUseCase.delete(user.userId(), collectionId);
    }

    /**
     * POST /api/v1/collections/{collectionId}/items — 내 지도에 저장한 장소를 컬렉션 맨 뒤에 담기, 200 CollectionDto.
     * 이미 담긴 장소는 건너뛰므로 같은 요청을 다시 보내도 결과가 같습니다.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 볼 수 없음</li>
     *   <li>403 COLLECTION_NOT_OWNER — 볼 수 있지만 내 것이 아님</li>
     *   <li>400 COLLECTION_HIDDEN — 관리자가 숨김</li>
     *   <li>400 NO_PLACE_SELECTED · TOO_MANY_PLACES(100곳 초과) · PLACE_NOT_SAVED(저장하지 않은 장소가 섞임, 아무것도 담지 않음)</li>
     * </ul>
     */
    @PostMapping("/collections/{collectionId}/items")
    public CollectionResponse addPlaces(@CurrentUser LoginUser user, @PathVariable String collectionId,
            @RequestBody AddCollectionPlacesRequest request) {
        CollectionResult result = collectionCommandUseCase.addPlaces(request.toCommand(user.userId(), collectionId));
        return CollectionResponse.of(result.collection(), result.owner(), result.mine());
    }

    /**
     * PUT /api/v1/collections/{collectionId}/items/reorder — 장소 순서 일괄 변경, 200 CollectionDto.
     * 보낸 장소를 보낸 순서대로 앞에 두고, 보내지 않은 장소는 기존 순서대로 뒤에 붙입니다.
     * 컬렉션에 없는 장소 · 형식이 틀린 id · 중복은 건너뜁니다. 표지는 순서상 첫 사진이라 바뀔 수 있습니다.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 볼 수 없음</li>
     *   <li>403 COLLECTION_NOT_OWNER — 볼 수 있지만 내 것이 아님</li>
     *   <li>400 COLLECTION_HIDDEN — 관리자가 숨김 · NO_PLACE_SELECTED — 빈 목록</li>
     * </ul>
     */
    @PutMapping("/collections/{collectionId}/items/reorder")
    public CollectionResponse reorderPlaces(@CurrentUser LoginUser user, @PathVariable String collectionId,
            @RequestBody ReorderCollectionPlacesRequest request) {
        CollectionResult result = collectionCommandUseCase.reorderPlaces(request.toCommand(user.userId(), collectionId));
        return CollectionResponse.of(result.collection(), result.owner(), result.mine());
    }

    /**
     * PUT /api/v1/collections/reorder — 내 컬렉션 순서 일괄 변경 (#584), 200 새 순서의 내 컬렉션 목록(GET /collections와 같음).
     * 보낸 컬렉션을 보낸 순서대로 앞에 두고, 보내지 않은 컬렉션은 기존 순서대로 뒤에 붙입니다.
     * 내 것이 아닌 컬렉션 · 삭제된 컬렉션 · 형식이 틀린 id · 중복은 건너뜁니다. 프로필 컬렉션 탭도 이 순서로 보입니다.
     * 경로가 PUT /collections/{collectionId}와 겹치지만 Spring은 고정 경로를 먼저 고릅니다.
     * <ul>
     *   <li>400 NO_COLLECTION_SELECTED — 빈 목록</li>
     * </ul>
     */
    @PutMapping("/collections/reorder")
    public List<CollectionResponse> reorderCollections(@CurrentUser LoginUser user,
            @RequestBody(required = false) ReorderCollectionsRequest request) {
        ReorderCollectionsRequest body = request == null ? new ReorderCollectionsRequest(null) : request;
        UserCollectionsResult result = collectionCommandUseCase.reorderCollections(body.toCommand(user.userId()));
        return result.collections().stream()
                .map(c -> CollectionResponse.of(c, result.owner(), result.mine()))
                .toList();
    }
}
