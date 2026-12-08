package com.pickong.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.dto.IssuedTokens;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.common.security.AccessTokenVerifier;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 로그인 상태 표시 쿠키(pickong_session, #332). 토큰을 쓸 때 함께 쓰이고(값 = Access 만료 시각, 수명 = Refresh),
 * 토큰을 지울 때 함께 지워지는지 실제 보안 필터 · 쿠키로 확인합니다.
 * 이 쿠키만 프론트 JS가 읽어야 해서 HttpOnly가 아닙니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SessionHintCookieIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TokenUseCase tokenUseCase;

    @Autowired
    AccessTokenVerifier accessTokenVerifier;

    @Autowired
    JdbcTemplate jdbc;

    private long userId;

    /**
     * 요청 처리 트랜잭션을 실제처럼 커밋해야 해서 롤백 방식을 쓰지 않습니다.
     * 같은 DB를 쓰는 다른 테스트의 데이터를 건드리지 않도록, 이름이 겹치지 않는 회원을 만들고 그 회원의 데이터만 지웁니다.
     */
    @BeforeEach
    void setUp() {
        String username = "hint_" + UUID.randomUUID().toString().substring(0, 8);
        userId = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, username);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
    }

    private MvcResult send(String path, String refreshToken) throws Exception {
        var request = post(path).servletPath("/api/v1").with(csrf());
        if (refreshToken != null) {
            request.cookie(new Cookie(AuthCookies.REFRESH_TOKEN, refreshToken));
        }
        return mvc.perform(request).andReturn();
    }

    private static String setCookie(MvcResult result, String name) {
        return result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith(name + "="))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " 쿠키가 응답에 없습니다"));
    }

    private static String cookieValue(String setCookieHeader) {
        return setCookieHeader.substring(setCookieHeader.indexOf('=') + 1, setCookieHeader.indexOf(';'));
    }

    @Test
    @DisplayName("재발급하면 로그인 상태 표시를 함께 쓴다: 값은 새 Access 만료 시각(epoch 초), Path=/, 수명은 Refresh와 같고 HttpOnly가 아니다")
    void refreshWritesSessionHint() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);

        MvcResult result = send("/api/v1/auth/refresh", issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        String hint = setCookie(result, AuthCookies.SESSION_HINT);
        assertThat(hint).contains("Path=/;", "Max-Age=604800", "SameSite=Lax", "Secure").doesNotContain("HttpOnly");
        String access = cookieValue(setCookie(result, AuthCookies.ACCESS_TOKEN));
        long accessExpiresAt = accessTokenVerifier.expiresAt(access).orElseThrow().getEpochSecond();
        assertThat(cookieValue(hint)).isEqualTo(String.valueOf(accessExpiresAt));
        // 토큰 쿠키는 그대로 HttpOnly
        assertThat(setCookie(result, AuthCookies.ACCESS_TOKEN)).contains("HttpOnly");
        assertThat(setCookie(result, AuthCookies.REFRESH_TOKEN)).contains("HttpOnly");
    }

    @Test
    @DisplayName("재발급에 실패하면(세션이 끝남) 토큰 쿠키와 함께 로그인 상태 표시도 지운다")
    void refreshFailureClearsSessionHint() throws Exception {
        MvcResult result = send("/api/v1/auth/refresh", "unknown-refresh-token");

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(setCookie(result, AuthCookies.SESSION_HINT)).contains("Max-Age=0", "Path=/;");
    }

    @Test
    @DisplayName("Refresh 쿠키 없이 재발급하면(표시 쿠키만 남은 세션) 401과 함께 로그인 상태 표시를 지운다: 시작 화면이 다시 피드로 보내지 않게 (#552)")
    void refreshWithoutRefreshCookieClearsSessionHint() throws Exception {
        MvcResult result = send("/api/v1/auth/refresh", null);

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(setCookie(result, AuthCookies.SESSION_HINT)).contains("Max-Age=0", "Path=/;");
    }

    @Test
    @DisplayName("로그아웃하면 로그인 상태 표시도 지운다")
    void logoutClearsSessionHint() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);

        MvcResult result = send("/api/v1/auth/logout", issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        assertThat(setCookie(result, AuthCookies.SESSION_HINT)).contains("Max-Age=0", "Path=/;");
    }
}
