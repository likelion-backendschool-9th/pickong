package com.pickong.collection.adapter.in.web;

import com.pickong.collection.adapter.in.web.response.CollectionSearchResponse;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 통합 검색 중 컬렉션 (common 5.20, #368).
 * {@code GET /search}는 경로가 하나지만 {@code type}마다 대상을 소유한 모듈이 받습니다(blueprint 3장 '통합 검색 · 장소 검색').
 */
@RestController
public class CollectionSearchController {

    private final CollectionSearchUseCase collectionSearchUseCase;

    public CollectionSearchController(CollectionSearchUseCase collectionSearchUseCase) {
        this.collectionSearchUseCase = collectionSearchUseCase;
    }

    /** GET /api/v1/search?q=&type=collection — 제목으로 컬렉션 찾기. 로그인 필수, 최대 50개. q가 없거나 비면 빈 목록 */
    @GetMapping(path = "/search", params = "type=collection")
    public CollectionSearchResponse search(@CurrentUser LoginUser viewer, @RequestParam(required = false) String q) {
        return CollectionSearchResponse.from(collectionSearchUseCase.search(viewer.userId(), q));
    }
}
