package com.pickong.common.security;

/** 관리자 화면 IP 차단 확인 SPI (#502). 구현은 admin 모듈이 하고 common은 차단 테이블을 모릅니다. */
public interface AdminIpBlockVerifier {
    /** 지금 차단 중인 IP인지 (기간이 지난 차단은 false) */
    boolean isBlocked(String ip);
}
