package com.pickong.admin.application.dto;

/**
 * 요청한 관리자 입장에서 본 관리자 계정 (#502).
 *
 * @param manageable     정지 · 해제 · 삭제 · 비밀번호 초기화를 할 수 있는지 (등급이 더 높고 본인이 아님)
 * @param roleChangeable 관리자 ↔ 스태프 역할을 바꿀 수 있는지 (최고 관리자만)
 * @param self           요청한 관리자 본인인지
 */
public record ManagedAdminAccount(AdminAccountView account, boolean manageable, boolean roleChangeable, boolean self) {
}
