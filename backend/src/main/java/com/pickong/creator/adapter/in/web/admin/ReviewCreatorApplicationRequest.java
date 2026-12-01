package com.pickong.creator.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.adapter.in.web.CreatorRequestJson;

record ReviewCreatorApplicationRequest(boolean approve, String rejectReason) {

    static ReviewCreatorApplicationRequest parse(String body) {
        var object = CreatorRequestJson.object(body);
        var approve = object.path("approve");
        if (!approve.isBoolean()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return new ReviewCreatorApplicationRequest(approve.asBoolean(), CreatorRequestJson.nullableText(object, "rejectReason"));
    }
}
