package com.pickong.user.adapter.in.web.request;

import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.user.application.dto.DefaultVisibility;
import java.util.Arrays;
import tools.jackson.databind.JsonNode;

/**
 * PUT /me/default-visibility 요청 본문 (전체): {@code {"post":"PUBLIC","collection":"PRIVATE"}} (#482).
 * <p>
 * {@link MapSettingsRequest}와 같은 이유로 JsonNode로 받아, 문자열이 정확히 PUBLIC · FOLLOWERS · PRIVATE 중 하나인지 봅니다.
 */
public record DefaultVisibilityRequest(JsonNode post, JsonNode collection) {

    /** @throws BusinessException 400 INVALID_INPUT — 빠짐 · null · 문자열이 아님 · 세 값이 아님 */
    public DefaultVisibility toDefaultVisibility() {
        return new DefaultVisibility(visibility(post), visibility(collection));
    }

    private static Visibility visibility(JsonNode value) {
        if (value == null || !value.isString()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String text = value.asString();
        return Arrays.stream(Visibility.values())
                .filter(v -> v.name().equals(text))
                .findFirst()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_INPUT));
    }
}
