package com.pickong.conversation.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;

/** 요청 본문의 문자열 id → 숫자 (프론트는 id를 문자열로 보냄) */
final class RequestIds {

    private RequestIds() {
    }

    /** @throws BusinessException 400 INVALID_INPUT — 양의 정수가 아님 */
    static long positiveLong(String value) {
        try {
            long id = Long.parseLong(value.trim());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 INVALID_INPUT
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
