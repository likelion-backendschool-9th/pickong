package com.pickong.admin.domain.vo;

/**
 * 관리자 기능별 권한과 그 기능을 쓸 수 있는 최소 역할 (#502).
 * 화면(frontend `_lib/permissions.ts`)도 같은 표를 씁니다. 바꾸면 양쪽과 common_blueprint를 함께 고칩니다.
 */
public enum AdminPermission {
    /** 회원 영구 정지, 제재 해제. 경고 · 기간 정지는 스태프도 가능 */
    SEVERE_SANCTION(AdminRole.OPERATOR),
    /** 지도 장소 생성 · 수정 · 삭제, 장소 사진 업로드 */
    WRITE_PLACES(AdminRole.OPERATOR),
    /** 유입 · 활성 · 콘텐츠 성과 · 탈퇴 분석, 대시보드 통계 */
    VIEW_ANALYTICS(AdminRole.OPERATOR),
    /** 크리에이터 신청 심사, 등급 부여 */
    REVIEW_CREATORS(AdminRole.OPERATOR),
    /** 크리에이터 등급 정의 생성 · 수수료 변경 */
    DEFINE_CREATOR_GRADES(AdminRole.SUPER_ADMIN),
    /** 환불 요청 조회, 승인 · 거절 */
    MANAGE_REFUNDS(AdminRole.OPERATOR),
    /** 컬렉션 판매 중지와 중지 해제 */
    MANAGE_COLLECTION_SALES(AdminRole.OPERATOR),
    /** 매출 현황 · 원장 조회와 CSV 다운로드 */
    VIEW_SALES(AdminRole.SUPER_ADMIN),
    /** 정산 마감 */
    CLOSE_SETTLEMENTS(AdminRole.SUPER_ADMIN),
    /** 운영 상태 · 유료 API 사용량 조회 */
    VIEW_SYSTEM_STATUS(AdminRole.OPERATOR),
    /** 유료 API 월 한도 · 차단 설정 변경 */
    MANAGE_API_LIMITS(AdminRole.SUPER_ADMIN),
    /** 약관 · 공지 조회 */
    VIEW_TERMS(AdminRole.OPERATOR),
    /** 전체 감사 기록 조회 */
    VIEW_AUDIT_LOGS(AdminRole.SUPER_ADMIN),
    /** 관리자 계정 메뉴. 실제로 관리할 수 있는 대상은 {@link AdminRole#canManage}로 정합니다 */
    MANAGE_ADMIN_ACCOUNTS(AdminRole.OPERATOR),
    /** 관리자 접속 기록(IP) 조회. 관리자는 본인 · 스태프 · 없는 아이디의 기록만 봅니다 */
    VIEW_ACCESS_LOGS(AdminRole.OPERATOR),
    /** 관리자 화면 IP 차단 · 해제. 관리자는 관리자가 막은 것만 풉니다 */
    MANAGE_IP_BLOCKS(AdminRole.OPERATOR),
    /** 관리자 · 스태프 사이의 역할 변경 */
    CHANGE_ADMIN_ROLES(AdminRole.SUPER_ADMIN);

    private final AdminRole minimum;

    AdminPermission(AdminRole minimum) {
        this.minimum = minimum;
    }

    public AdminRole minimum() {
        return minimum;
    }
}
