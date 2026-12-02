package com.pickong.collection.domain;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;

/** 컬렉션(collection) 모듈 오류 코드. 화면은 message를 그대로 표시합니다. */
@Getter
public enum CollectionErrorCode implements ErrorCode {

    /** 제목이 없거나 공백뿐 (mock과 같은 코드) */
    NO_TITLE(400, "컬렉션 이름을 입력해 주세요."),
    /** 제목이 Collection.MAX_TITLE_LENGTH(30자)를 넘음 */
    TITLE_TOO_LONG(400, "컬렉션 이름은 30자까지 쓸 수 있어요."),
    /** 설명이 Collection.MAX_DESCRIPTION_LENGTH(200자)를 넘음 */
    DESCRIPTION_TOO_LONG(400, "설명은 200자까지 쓸 수 있어요."),
    /** PUBLIC · FOLLOWERS · PRIVATE가 아님 */
    INVALID_VISIBILITY(400, "공개 범위를 확인해 주세요."),
    /** LIME · GREEN · BROWN이 아님 */
    INVALID_PIN_COLOR(400, "핀 색을 확인해 주세요."),
    /**
     * 유료 컬렉션(price)은 크리에이터 판매 자격 확인(creator 모듈의 SellerQueryUseCase)이 생긴 뒤 받습니다.
     * 받고 무시하면 무료로 만들어져 성공처럼 보이므로 명시적으로 거절합니다.
     */
    PAID_COLLECTION_NOT_SUPPORTED(400, "유료 컬렉션은 아직 만들 수 없어요.");

    private final int status;
    private final String message;

    CollectionErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
