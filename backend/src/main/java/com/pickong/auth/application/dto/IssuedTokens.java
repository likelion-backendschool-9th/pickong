package com.pickong.auth.application.dto;

import java.time.Duration;

/**
 * 발급된 토큰 쌍. 웹 어댑터가 받아서 httpOnly 쿠키로 내려주고, 응답 본문에는 담지 않습니다.
 *
 * @param accessToken  Access Token(JWT, 15분)
 * @param refreshToken  Refresh Token 원문(7일). DB에는 해시만 있고 원문은 이 순간에만 존재합니다
 * @param refreshMaxAge 발급 시점에 Refresh Token이 남은 수명. 보통 7일이고, 세션 최대 수명(#553)이 가까우면 그만큼 짧습니다.
 *                      Refresh 쿠키 · 로그인 상태 표시 쿠키의 Max-Age로 써서 토큰과 쿠키가 함께 만료되게 합니다
 */
public record IssuedTokens(String accessToken, String refreshToken, Duration refreshMaxAge) {

    /** 실수로 로그에 찍혀도 토큰이 노출되지 않게 합니다. */
    @Override
    public String toString() {
        return "IssuedTokens[***]";
    }
}
