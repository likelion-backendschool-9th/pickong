package com.pickong.admin.application.port.out;

import com.pickong.admin.application.dto.AdminAccountView;
import java.util.List;
import java.util.Optional;

/** 관리자 계정 목록 · 상세 조회 (작업 기록 수와 만든 사람 아이디를 붙임) */
public interface AdminAccountQueryPort {

    /** 모든 계정. 역할 등급 높은 순 → 아이디 순 */
    List<AdminAccountView> findAll();

    Optional<AdminAccountView> findById(long id);
}
