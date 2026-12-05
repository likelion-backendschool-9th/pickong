package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.application.dto.CreateCollectionCommand;
import tools.jackson.databind.JsonNode;

/**
 * POST /collections 요청 본문. 프론트 CollectionInput과 같은 모양입니다:
 * {@code {"title":"성수 카페","description":"","visibility":"PRIVATE","pinColor":"LIME","price":null}}
 * <p>
 * 이름(title)만 필수입니다. visibility · pinColor는 문자열로 받아, 모르는 값이면 모듈 오류 코드(400)로 답합니다.
 */
public record CreateCollectionRequest(
        String title,
        String description,
        String visibility,
        String pinColor,
        JsonNode price) {

    public CreateCollectionCommand toCommand(long userId) {
        return new CreateCollectionCommand(userId, title, description, visibility, pinColor, CollectionPriceJson.read(price));
    }
}
