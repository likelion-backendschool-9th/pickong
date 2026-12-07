package com.pickong.admin.domain;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;

/** 관리자(admin) 모듈 오류 코드. */
@Getter
public enum AdminErrorCode implements ErrorCode {

    /** 관리자 아이디 형식이 맞지 않음 */
    INVALID_ADMIN_USERNAME(400, "아이디는 영문 소문자로 시작하는 4~30자로, 영문 소문자 · 숫자 · 밑줄(_) · 마침표(.) · 하이픈(-)만 쓸 수 있어요."),
    /** 비밀번호 형식이 맞지 않음 */
    INVALID_ADMIN_PASSWORD(400, "비밀번호는 8자 이상, 72바이트 이하로 영문과 숫자를 함께 써 주세요."),
    /** 사유가 없거나 200자를 넘음 */
    INVALID_ADMIN_REASON(400, "사유를 200자 안으로 적어 주세요."),
    /** 이미 있는 아이디 (삭제된 계정의 아이디도 다시 쓰지 않음) */
    ADMIN_USERNAME_TAKEN(409, "이미 사용 중인 아이디예요."),
    /** 지금 상태에서 할 수 없는 작업 (정지된 계정 정지, 삭제된 계정 변경 등) */
    ADMIN_STATUS_CONFLICT(409, "계정 상태가 바뀌었어요. 다시 확인해 주세요."),
    /** 관리자 계정이 없거나 볼 수 없음 */
    ADMIN_NOT_FOUND(404, "관리자 계정을 찾을 수 없어요.");

    private final int status;
    private final String message;

    AdminErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
