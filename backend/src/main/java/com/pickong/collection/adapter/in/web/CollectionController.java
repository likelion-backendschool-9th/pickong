package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.request.CreateCollectionRequest;
import com.pickong.collection.adapter.in.web.response.CollectionDetailResponse;
import com.pickong.collection.adapter.in.web.response.CollectionResponse;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.application.port.in.CollectionQueryUseCase;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 컬렉션 목록 · 만들기 · 상세.
 * 상세(GET /collections/{collectionId})만 공유 링크라 로그인 없이 열 수 있고(SecurityConfig), 나머지는 로그인이 필요합니다.
 * POST는 CSRF 헤더도 필요합니다.
 */
@RestController
public class CollectionController {

    private final CollectionQueryUseCase collectionQueryUseCase;
    private final CollectionCommandUseCase collectionCommandUseCase;

    public CollectionController(CollectionQueryUseCase collectionQueryUseCase,
            CollectionCommandUseCase collectionCommandUseCase) {
        this.collectionQueryUseCase = collectionQueryUseCase;
        this.collectionCommandUseCase = collectionCommandUseCase;
    }

    /** GET /api/v1/collections — 내가 만든 컬렉션. 공개 범위와 관계없이 모두, 최신순. 프론트 CollectionDto 배열 */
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
     *   <li>400 PAID_COLLECTION_NOT_SUPPORTED — 가격(price)을 보냄 (판매 자격 확인 전까지)</li>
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
}
