package com.pickong.admin.application.dto;

import com.pickong.admin.domain.vo.AdminRole;

/** 로그인 · 권한 확인용 활성 관리자 요약. 잠금 조회({@code lockActiveAccountForShare})에서는 username이 null입니다 */
public record AdminAccount(long id, String username, AdminRole role) { }
