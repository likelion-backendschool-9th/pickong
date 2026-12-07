package com.pickong.auth.adapter.in.security;

import com.pickong.auth.adapter.out.external.jwt.JwtProperties;
import com.pickong.auth.application.dto.IssuedTokens;
import com.pickong.auth.application.port.out.RestoreTokenPort;
import com.pickong.auth.application.port.out.SignupTokenPort;
import com.pickong.auth.application.service.RefreshTokenProperties;
import com.pickong.common.security.AccessTokenVerifier;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 인증 관련 쿠키(Access · Refresh · 임시 가입 · OAuth state)를 응답에 쓰고 지웁니다.
 * 모든 쿠키가 같은 보안 속성을 갖도록 쿠키는 이 클래스에서만 만듭니다.
 * <p>
 * 모든 인증 쿠키의 공통 속성:
 * <ul>
 *   <li>HttpOnly: 프론트 JS가 읽을 수 없음 → XSS로 토큰을 훔쳐 가지 못함.
 *       예외는 토큰이 아닌 로그인 상태 표시({@link AuthCookies#SESSION_HINT}, Access 만료 시각만 담음) 하나입니다</li>
 *   <li>SameSite=Lax: 다른 사이트의 POST · fetch에는 실리지 않음 (CSRF 1차 방어)</li>
 *   <li>Secure: HTTPS에서만 전송 (설정, 로컬만 끔)</li>
 *   <li>Domain: 기본은 지금 도메인만 (설정)</li>
 * </ul>
 */
@Component
@EnableConfigurationProperties(AuthCookieProperties.class)
public class TokenCookieWriter {

    private final AuthCookieProperties cookieProperties;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;
    private final AccessTokenVerifier accessTokens;

    public TokenCookieWriter(AuthCookieProperties cookieProperties, JwtProperties jwtProperties,
            RefreshTokenProperties refreshTokenProperties, AccessTokenVerifier accessTokens) {
        this.cookieProperties = cookieProperties;
        this.accessTokenTtl = jwtProperties.accessTokenTtl();
        this.refreshTokenTtl = refreshTokenProperties.ttl();
        this.accessTokens = accessTokens;
    }

    /**
     * 발급된 두 토큰을 쿠키로 씁니다.
     * 쿠키 수명(Max-Age)을 토큰 수명과 같게 둬서, 토큰이 만료되면 브라우저도 쿠키를 지웁니다.
     * Refresh 쿠키가 14일 유지되므로 브라우저를 껐다 켜도 로그인 상태가 이어집니다.
     * <p>
     * 로그인 상태 표시(pickong_session, #332)도 함께 씁니다. 값은 Access Token 만료 시각(epoch 초)이고 수명은 Refresh와 같아서,
     * Access 쿠키가 지워진 뒤에도 프론트가 "로그인했지만 Access가 만료됨"을 알고 요청 전에 재발급할 수 있습니다.
     */
    public void write(HttpServletResponse response, IssuedTokens tokens) {
        add(response, cookie(AuthCookies.ACCESS_TOKEN, tokens.accessToken(), AuthCookies.ACCESS_TOKEN_PATH, accessTokenTtl));
        add(response, cookie(AuthCookies.REFRESH_TOKEN, tokens.refreshToken(), AuthCookies.REFRESH_TOKEN_PATH, refreshTokenTtl));
        Instant accessExpiresAt = accessTokens.expiresAt(tokens.accessToken()).orElseGet(() -> Instant.now().plus(accessTokenTtl));
        add(response, sessionHint(String.valueOf(accessExpiresAt.getEpochSecond()), refreshTokenTtl));
    }

    /**
     * 두 쿠키와 로그인 상태 표시를 지웁니다. (같은 이름 · 경로 · 도메인으로 Max-Age=0을 보내면 브라우저가 삭제)
     * 로그아웃과 재발급 실패(만료 · 재사용 · 정지) 때 씁니다.
     */
    public void clear(HttpServletResponse response) {
        add(response, cookie(AuthCookies.ACCESS_TOKEN, "", AuthCookies.ACCESS_TOKEN_PATH, Duration.ZERO));
        add(response, cookie(AuthCookies.REFRESH_TOKEN, "", AuthCookies.REFRESH_TOKEN_PATH, Duration.ZERO));
        add(response, sessionHint("", Duration.ZERO));
    }

    /**
     * 신규 회원의 임시 가입 토큰 쿠키(pickong_signup, 30분)를 씁니다.
     * Path=/api/v1/auth라 온보딩 API에만 실리고, 다른 API · 프론트 JS에는 보이지 않습니다.
     */
    public void writeSignup(HttpServletResponse response, String signupToken) {
        add(response, cookie(AuthCookies.SIGNUP_TOKEN, signupToken, AuthCookies.SIGNUP_TOKEN_PATH, SignupTokenPort.TTL));
    }

    /** 임시 가입 토큰 쿠키를 지웁니다. (기존 회원으로 로그인했을 때 · 가입 완료 · 가입 그만두기) */
    public void clearSignup(HttpServletResponse response) {
        add(response, cookie(AuthCookies.SIGNUP_TOKEN, "", AuthCookies.SIGNUP_TOKEN_PATH, Duration.ZERO));
    }

    /**
     * 탈퇴 유예 중인 회원의 탈퇴 취소 토큰 쿠키(pickong_restore, 10분)를 씁니다.
     * 가입 쿠키처럼 Path=/api/v1/auth라 인증 API에만 실리고, 프론트 JS에는 보이지 않습니다.
     */
    public void writeRestore(HttpServletResponse response, String restoreToken) {
        add(response, cookie(AuthCookies.RESTORE_TOKEN, restoreToken, AuthCookies.RESTORE_TOKEN_PATH, RestoreTokenPort.TTL));
    }

    /** 탈퇴 취소 토큰 쿠키를 지웁니다. (취소 완료 · 그만두기 · 만료) */
    public void clearRestore(HttpServletResponse response) {
        add(response, cookie(AuthCookies.RESTORE_TOKEN, "", AuthCookies.RESTORE_TOKEN_PATH, Duration.ZERO));
    }

    /**
     * OAuth 로그인 중간 상태(state) 쿠키(pickong_oauth, 10분)를 씁니다.
     * 카카오 · Google에서 돌아오는 콜백은 다른 사이트에서 시작된 이동(GET)이라, SameSite=Lax 쿠키가 함께 옵니다.
     */
    public void writeOAuthState(HttpServletResponse response, String stateToken, Duration maxAge) {
        add(response, cookie(AuthCookies.OAUTH_STATE, stateToken, AuthCookies.OAUTH_STATE_PATH, maxAge));
    }

    /** OAuth state 쿠키를 지웁니다. 콜백에서 한 번 쓰면 바로 지워 같은 state를 다시 쓸 수 없게 합니다. */
    public void clearOAuthState(HttpServletResponse response) {
        add(response, cookie(AuthCookies.OAUTH_STATE, "", AuthCookies.OAUTH_STATE_PATH, Duration.ZERO));
    }

    /** 로그인 상태 표시. 토큰이 아니라 프론트 JS가 읽어야 해서 이 쿠키만 HttpOnly가 아닙니다 (#332). */
    private ResponseCookie sessionHint(String value, Duration maxAge) {
        return cookie(AuthCookies.SESSION_HINT, value, AuthCookies.SESSION_HINT_PATH, maxAge, false);
    }

    /** 공통 속성을 붙인 쿠키 하나를 만듭니다. */
    private ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
        return cookie(name, value, path, maxAge, true);
    }

    private ResponseCookie cookie(String name, String value, String path, Duration maxAge, boolean httpOnly) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(httpOnly)
                .secure(cookieProperties.secure())
                .sameSite("Lax")
                .path(path)
                .maxAge(maxAge);
        if (cookieProperties.domain() != null) {
            builder.domain(cookieProperties.domain());
        }
        return builder.build();
    }

    private static void add(HttpServletResponse response, ResponseCookie cookie) {
        // addHeader: 쿠키 여러 개를 각각의 Set-Cookie 헤더로 보냅니다. (setHeader는 앞의 것을 덮어씀)
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
