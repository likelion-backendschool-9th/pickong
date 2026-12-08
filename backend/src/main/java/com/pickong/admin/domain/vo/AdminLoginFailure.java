package com.pickong.admin.domain.vo;

/** 로그인 실패 사유 (#502). 응답은 모두 같은 오류라 기록에서만 구분합니다 */
public enum AdminLoginFailure {
    /** 없는 아이디이거나 비밀번호가 틀림 */
    BAD_CREDENTIALS,
    /** 비밀번호는 맞지만 정지 · 삭제된 계정 */
    INACTIVE_ACCOUNT,
    /** 차단된 IP에서 시도 */
    BLOCKED_IP,
    /** 짧은 시간에 너무 많이 시도 */
    TOO_MANY_ATTEMPTS
}
