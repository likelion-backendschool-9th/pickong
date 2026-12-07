package com.pickong.admin.domain.vo;

/**
 * 관리자 계정 상태.
 */
public enum AdminStatus {
    ACTIVE,
    /** 정지. 로그인할 수 없고 상위 관리자가 해제할 수 있습니다 */
    DISABLED,
    /** 삭제. 되돌릴 수 없으며 작업 기록 때문에 행은 남습니다 */
    DELETED
}
