package com.pickong.inquiry.domain.policy;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;

/** 문의 내용 규칙: 앞뒤 공백 제거, 비어 있으면 안 됨, 최대 2,000자(코드 포인트 기준) */
public final class InquiryContentPolicy {

    public static final int MAX_LENGTH = 2000;
    /** 탈퇴 익명화 때 문의 내용을 대신하는 문구 */
    public static final String ERASED_CONTENT = "탈퇴로 삭제된 문의";

    private InquiryContentPolicy() {
    }

    /** 저장할 내용으로 정리. 규칙을 어기면 400 */
    public static String normalize(String content) {
        if (content == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String stripped = content.strip();
        if (stripped.isEmpty() || stripped.codePointCount(0, stripped.length()) > MAX_LENGTH) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return stripped;
    }
}
