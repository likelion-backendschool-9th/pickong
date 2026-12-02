package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.request.CreateCollectionRequest;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 컬렉션 목록 · 만들기. 로그인이 필요하고, POST는 CSRF 헤더도 필요합니다.
 * 상세(GET /collections/{collectionId}) · 수정 · 삭제는 별도 작업입니다.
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
}
