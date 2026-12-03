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
    PAID_COLLECTION_NOT_SUPPORTED(400, "유료 컬렉션은 아직 만들 수 없어요."),
    /** 핀 아이콘이 Collection.MAX_PIN_ICON_LENGTH(30자, ERD pin_icon 길이)를 넘음 */
    PIN_ICON_TOO_LONG(400, "핀 아이콘을 확인해 주세요."),
    /**
     * 수정하면서 컬렉션에서 장소 빼기(removePlaceIds)는 #288(장소 제거 API)에서 지원합니다.
     * 받고 무시하면 빠진 것처럼 보이므로 명시적으로 거절합니다. 빈 목록은 받습니다.
     */
    PLACE_REMOVAL_NOT_SUPPORTED(400, "컬렉션에서 장소 빼기는 아직 지원하지 않아요."),
    /** 없거나, 삭제됐거나, 볼 수 없는 컬렉션 (공개 범위 밖 · 차단 · 관리자 숨김). 있다는 사실도 드러내지 않음 */
    COLLECTION_NOT_FOUND(404, "컬렉션을 찾을 수 없어요."),
    /** 볼 수는 있지만 내 컬렉션이 아님 (수정 · 삭제) */
    COLLECTION_NOT_OWNER(403, "내 컬렉션만 수정 · 삭제할 수 있어요."),
    /** 관리자가 숨긴 컬렉션은 소유자도 수정할 수 없음 (삭제는 가능) */
    COLLECTION_HIDDEN(400, "숨김 처리된 컬렉션은 수정할 수 없어요.");

    private final int status;
    private final String message;

    CollectionErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
