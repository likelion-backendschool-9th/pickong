package com.pickong.auth.adapter.in.security;

/**
 * 인증 쿠키 이름 · 경로. 이름은 프론트 mock(frontend/mocks/handlers/auth.ts)과 같습니다.
 * 쿠키를 쓰고 지우는 일은 {@link TokenCookieWriter}가 합니다.
 */
public final class AuthCookies {

    /** Access Token(JWT). 모든 API에 필요해서 Path=/ */
    public static final String ACCESS_TOKEN = "pickong_at";
    public static final String ACCESS_TOKEN_PATH = "/";

    /** Refresh Token. 재발급 · 로그아웃 같은 인증 API에만 실리도록 Path=/api/v1/auth */
    public static final String REFRESH_TOKEN = "pickong_rt";
    public static final String REFRESH_TOKEN_PATH = "/api/v1/auth";

    /**
     * 로그인 상태 표시(#332). 값은 Access Token 만료 시각(epoch 초)이고, 프론트 JS가 읽도록 이 쿠키만 HttpOnly가 아닙니다.
     * Access 쿠키는 15분 뒤 브라우저가 지워 서버가 비로그인과 구분할 수 없으므로, 프론트가 이 값을 보고 요청 전에 미리 재발급합니다.
     * 인증에는 쓰지 않아 노출돼도 할 수 있는 일이 없습니다. 수명은 Refresh와 같습니다.
     */
    public static final String SESSION_HINT = "pickong_session";
    public static final String SESSION_HINT_PATH = "/";

    /** 신규 회원의 임시 가입 토큰. 온보딩 API(/api/v1/auth/signup)에만 필요 */
    public static final String SIGNUP_TOKEN = "pickong_signup";
    public static final String SIGNUP_TOKEN_PATH = "/api/v1/auth";

    /** 탈퇴 유예 중인 회원의 탈퇴 취소 토큰. 탈퇴 취소 API(/api/v1/auth/withdrawal)에만 필요 */
    public static final String RESTORE_TOKEN = "pickong_restore";
    public static final String RESTORE_TOKEN_PATH = "/api/v1/auth";

    /** OAuth 로그인 시작 ~ 콜백 사이의 state. OAuth 경로에만 필요 */
    public static final String OAUTH_STATE = "pickong_oauth";
    public static final String OAUTH_STATE_PATH = "/api/v1/auth/oauth2";

    private AuthCookies() {
    }
}
