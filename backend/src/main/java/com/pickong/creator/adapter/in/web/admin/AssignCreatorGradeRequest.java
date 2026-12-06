package com.pickong.creator.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.adapter.in.web.CreatorRequestJson;
import tools.jackson.databind.JsonNode;

record AssignCreatorGradeRequest(long gradeId) {

    static AssignCreatorGradeRequest parse(String body) {
        JsonNode gradeId = CreatorRequestJson.object(body).path("gradeId");
        if (!gradeId.isIntegralNumber() || !gradeId.canConvertToLong()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return new AssignCreatorGradeRequest(gradeId.asLong());
    }
}
