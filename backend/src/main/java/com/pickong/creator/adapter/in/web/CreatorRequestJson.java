package com.pickong.creator.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

/** 크리에이터 쓰기 요청의 JSON 타입과 중복 키를 바인딩 전에 확인합니다. */
public final class CreatorRequestJson {

    private static final ObjectReader READER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build().reader();

    private CreatorRequestJson() { }

    public static JsonNode object(String body) {
        try {
            JsonNode node = READER.readTree(body);
            if (!node.isObject()) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            return node;
        } catch (JacksonException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    public static String nullableText(JsonNode node, String name) {
        JsonNode value = node.path(name);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return value.asString();
    }
}
