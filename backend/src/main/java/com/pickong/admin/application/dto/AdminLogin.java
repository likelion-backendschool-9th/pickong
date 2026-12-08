package com.pickong.admin.application.dto;

/**
 * 로그인 결과. 세션에는 계정 id와 함께 {@code sessionVersion}을 담아,
 * 비밀번호가 초기화되면 그 세션이 다음 요청부터 끊기게 합니다 (#502).
 */
public record AdminLogin(AdminAccount account, int sessionVersion) { }
