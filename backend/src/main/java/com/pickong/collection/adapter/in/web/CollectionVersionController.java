package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.response.CollectionVersionDetailResponse;
import com.pickong.collection.adapter.in.web.response.CollectionVersionResponse;
import com.pickong.collection.application.port.in.CollectionVersionQueryUseCase;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매 버전(구매 시점 스냅샷) 목록 · 상세 (#290 · #291). 로그인 필수, 소유자 전용입니다.
 * 버전은 구매가 승인될 때 내용이 바뀌었으면 하나씩 생깁니다. 구매자는 /me/purchases/{purchaseId}/snapshot을 씁니다.
 */
@RestController
public class CollectionVersionController {

    private final CollectionVersionQueryUseCase versions;

    public CollectionVersionController(CollectionVersionQueryUseCase versions) {
        this.versions = versions;
    }

    /**
     * GET /api/v1/collections/{collectionId}/versions — 최신 버전부터. 판매된 적 없으면 빈 배열.
     * <ul>
     *   <li>404 COLLECTION_NOT_FOUND — 없음 · 삭제 · 형식이 틀린 id · 볼 수 없음</li>
     *   <li>403 COLLECTION_VERSIONS_OWNER_ONLY — 볼 수 있지만 내 것이 아님</li>
     * </ul>
     */
    @GetMapping("/collections/{collectionId}/versions")
    public List<CollectionVersionResponse> list(@CurrentUser LoginUser user, @PathVariable String collectionId) {
        return versions.versions(user.userId(), collectionId).stream().map(CollectionVersionResponse::from).toList();
    }

    /**
     * GET /api/v1/collections/{collectionId}/versions/{versionNo} — 버전 내용과 장소(순서대로).
     * <ul>
     *   <li>목록과 같은 오류</li>
     *   <li>404 COLLECTION_VERSION_NOT_FOUND — 없는 번호 · 형식이 틀린 번호</li>
     * </ul>
     */
    @GetMapping("/collections/{collectionId}/versions/{versionNo}")
    public CollectionVersionDetailResponse detail(@CurrentUser LoginUser user, @PathVariable String collectionId,
            @PathVariable String versionNo) {
        return CollectionVersionDetailResponse.from(versions.version(user.userId(), collectionId, versionNo));
    }
}
