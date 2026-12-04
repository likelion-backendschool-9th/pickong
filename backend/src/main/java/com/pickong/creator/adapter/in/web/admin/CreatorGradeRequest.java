package com.pickong.creator.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.adapter.in.web.CreatorRequestJson;
import java.math.BigDecimal;
import tools.jackson.databind.JsonNode;

record CreatorGradeRequest(String name, BigDecimal feeRate) {

    static CreatorGradeRequest create(String body) {
        JsonNode object = CreatorRequestJson.object(body);
        return new CreatorGradeRequest(requiredName(object), requiredFee(object));
    }

    static BigDecimal feeOnly(String body) {
        return requiredFee(CreatorRequestJson.object(body));
    }

    private static String requiredName(JsonNode object) {
        String name = CreatorRequestJson.nullableText(object, "name");
        if (name == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return name;
    }

    private static BigDecimal requiredFee(JsonNode object) {
        JsonNode fee = object.path("feeRate");
        if (!fee.isNumber()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return fee.decimalValue();
    }
}
