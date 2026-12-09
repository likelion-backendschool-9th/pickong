package com.pickong.auth.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.dto.IssuedTokens;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.auth.application.port.out.RefreshTokenPersistencePort;
import com.pickong.auth.domain.model.RefreshToken;
import com.pickong.auth.domain.vo.RawRefreshToken;
import com.pickong.common.security.AccessTokenVerifier;
import com.pickong.common.security.LoginUser;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 재발급 · 로그아웃 통합 테스트. 실제 PostgreSQL · 보안 필터 · 쿠키를 그대로 거칩니다.
 * 로그인 API는 4단계에서 생기므로, 세션은 {@link TokenUseCase#issue}로 직접 만들어 씁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TokenFlowIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TokenUseCase tokenUseCase;

    @Autowired
    RefreshTokenPersistencePort refreshTokens;

    @Autowired
    AccessTokenVerifier accessTokenVerifier;

    @Autowired
    JdbcTemplate jdbc;

    private long userId;

    @BeforeEach
    void setUp() {
        // 테스트마다 깨끗한 상태에서 시작합니다. (요청 처리 트랜잭션을 실제처럼 커밋해야 해서 롤백 방식을 쓰지 않음)
        // 외래 키 순서대로 지웁니다. (같은 DB를 쓰는 다른 테스트 클래스와 섞이지 않게)
        jdbc.update("DELETE FROM refresh_reuse_days");
        jdbc.update("DELETE FROM user_terms_agreements");
        jdbc.update("DELETE FROM user_social_accounts");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM users");
        userId = jdbc.queryForObject("INSERT INTO users (username) VALUES ('seoyeon') RETURNING id", Long.class);
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1");
    }

    private MvcResult refresh(String rawRefreshToken) throws Exception {
        MockHttpServletRequestBuilder request = api(post("/api/v1/auth/refresh")).with(csrf());
        if (rawRefreshToken != null) {
            request.cookie(new Cookie(AuthCookies.REFRESH_TOKEN, rawRefreshToken));
        }
        return mvc.perform(request).andReturn();
    }

    private RefreshToken stored(String rawRefreshToken) {
        return refreshTokens.findByTokenHash(new RawRefreshToken(rawRefreshToken).hash()).orElseThrow();
    }

    private List<String> familyRevokedAt(String family) {
        return jdbc.queryForList("SELECT CAST(revoked_at AS TEXT) FROM refresh_tokens WHERE family = ?", String.class, family);
    }

    /** 응답의 Set-Cookie 중 이름이 같은 것 */
    private static String setCookie(MvcResult result, String name) {
        return result.getResponse().getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith(name + "="))
                .findFirst()
                .orElseThrow(() -> new AssertionError(name + " 쿠키가 응답에 없습니다"));
    }

    private static String cookieValue(String setCookieHeader) {
        return setCookieHeader.substring(setCookieHeader.indexOf('=') + 1, setCookieHeader.indexOf(';'));
    }

    private static void assertCookiesCleared(MvcResult result) {
        assertThat(setCookie(result, AuthCookies.ACCESS_TOKEN)).contains("Max-Age=0");
        assertThat(setCookie(result, AuthCookies.REFRESH_TOKEN)).contains("Max-Age=0").contains("Path=/api/v1/auth");
    }

    @Test
    @DisplayName("재발급 성공: 204 + 새 쿠키 두 개, 쓴 토큰은 폐기되고 같은 family로 새 토큰이 생긴다")
    void refreshRotates() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        String accessCookie = setCookie(result, AuthCookies.ACCESS_TOKEN);
        String refreshCookie = setCookie(result, AuthCookies.REFRESH_TOKEN);
        assertThat(accessCookie).contains("Path=/;", "Max-Age=900", "HttpOnly", "SameSite=Lax", "Secure");
        assertThat(refreshCookie).contains("Path=/api/v1/auth", "Max-Age=604800", "HttpOnly", "SameSite=Lax", "Secure");

        String newRefresh = cookieValue(refreshCookie);
        assertThat(newRefresh).isNotEqualTo(issued.refreshToken());
        assertThat(stored(issued.refreshToken()).getRevokedAt()).as("쓴 토큰은 폐기").isNotNull();
        RefreshToken next = stored(newRefresh);
        assertThat(next.getFamily()).isEqualTo(family);
        assertThat(next.getRevokedAt()).isNull();
        assertThat(next.getExpiresAt()).isAfter(OffsetDateTime.now().plusDays(6));
        assertThat(accessTokenVerifier.verify(cookieValue(accessCookie))).contains(new LoginUser(userId));
    }

    /** 이미 폐기된 토큰의 폐기 시각을 과거로 옮깁니다. (재시도 유예 30초가 지난 상황) */
    private void revokedAgo(String rawRefreshToken, int seconds) {
        jdbc.update("UPDATE refresh_tokens SET revoked_at = now() - make_interval(secs => ?) WHERE token_hash = ?",
                seconds, new RawRefreshToken(rawRefreshToken).hash());
    }

    private List<String> activeTokenHashes(String family) {
        return jdbc.queryForList("SELECT token_hash FROM refresh_tokens WHERE family = ? AND revoked_at IS NULL", String.class, family);
    }

    @Test
    @DisplayName("유예 시간(30초)이 지난 뒤 이미 바뀐 토큰이 다시 오면 401 REFRESH_TOKEN_REUSED, 쿠키 삭제, 같은 family 전체 폐기")
    void reuseRevokesFamily() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        String rotated = cookieValue(setCookie(refresh(issued.refreshToken()), AuthCookies.REFRESH_TOKEN));
        revokedAgo(issued.refreshToken(), 31);

        MvcResult reused = refresh(issued.refreshToken());

        assertThat(reused.getResponse().getStatus()).isEqualTo(401);
        assertThat(reused.getResponse().getContentAsString()).contains("\"code\":\"REFRESH_TOKEN_REUSED\"");
        assertCookiesCleared(reused);
        assertThat(familyRevokedAt(family)).as("family의 모든 토큰이 폐기").doesNotContainNull();

        // 정상 사용자가 갖고 있던 최신 토큰도 함께 폐기되어, 공격자와 사용자 모두 다시 로그인해야 합니다.
        MvcResult afterReuse = refresh(rotated);
        assertThat(afterReuse.getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("재발급 응답을 못 받고 유예 시간 안에 옛 토큰으로 다시 오면 204: 직전에 받은 토큰은 폐기되고 같은 family로 새 토큰이 생긴다")
    void retryWithinGraceRotatesAgain() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        // 서버는 로테이션했지만 이 응답이 브라우저에 반영되지 않았다고 봅니다.
        String lost = cookieValue(setCookie(refresh(issued.refreshToken()), AuthCookies.REFRESH_TOKEN));
        revokedAgo(issued.refreshToken(), 29);

        MvcResult retried = refresh(issued.refreshToken());

        assertThat(retried.getResponse().getStatus()).isEqualTo(204);
        String next = cookieValue(setCookie(retried, AuthCookies.REFRESH_TOKEN));
        assertThat(next).isNotIn(issued.refreshToken(), lost);
        assertThat(stored(lost).getRevokedAt()).as("받지 못한 토큰은 폐기").isNotNull();
        assertThat(stored(next).getFamily()).isEqualTo(family);
        assertThat(activeTokenHashes(family)).as("살아 있는 토큰은 새 토큰 하나").containsExactly(new RawRefreshToken(next).hash());

        // 세션이 그대로 이어집니다.
        assertThat(refresh(next).getResponse().getStatus()).isEqualTo(204);
    }

    /** 재사용 일별 집계(#540) 행: "결과/원인/경과 구간=건수" */
    private List<String> reuseStats() {
        return jdbc.queryForList(
                "SELECT outcome || '/' || reason || '/' || elapsed_bucket || '=' || count FROM refresh_reuse_days ORDER BY 1",
                String.class);
    }

    @Test
    @DisplayName("재사용으로 세션을 폐기해 401이어도 커밋 뒤 집계된다 (#540)")
    void reuseIsCountedAfterCommit() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        refresh(issued.refreshToken());
        revokedAgo(issued.refreshToken(), 31);

        assertThat(refresh(issued.refreshToken()).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(issued.refreshToken()).getResponse().getStatus()).isEqualTo(401);

        assertThat(reuseStats()).containsExactly("REVOKED/GRACE_EXPIRED/UNDER_5M=2");
    }

    @Test
    @DisplayName("유예 재발급도 집계된다 (#540)")
    void graceRetryIsCounted() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        refresh(issued.refreshToken());
        revokedAgo(issued.refreshToken(), 5);

        assertThat(refresh(issued.refreshToken()).getResponse().getStatus()).isEqualTo(204);

        assertThat(reuseStats()).containsExactly("GRACE_RETRY/WITHIN_GRACE/UNDER_30S=1");
    }

    @Test
    @DisplayName("로그아웃 직후에는 유예 시간 안이어도 옛 토큰으로 재발급할 수 없다 (401 REFRESH_TOKEN_REUSED)")
    void retryAfterLogoutIsRejected() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        String rotated = cookieValue(setCookie(refresh(issued.refreshToken()), AuthCookies.REFRESH_TOKEN));
        tokenUseCase.logout(rotated);

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"REFRESH_TOKEN_REUSED\"");
        assertThat(activeTokenHashes(family)).isEmpty();
    }

    @Test
    @DisplayName("정지된 회원은 유예 시간 안의 재시도라도 401 ACCOUNT_UNAVAILABLE, 세션이 폐기된다")
    void retryBySuspendedUserIsRejected() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        refresh(issued.refreshToken());
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", userId);

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"ACCOUNT_UNAVAILABLE\"");
        assertThat(activeTokenHashes(family)).isEmpty();
    }

    /** family가 이만큼 전에 시작된 것으로 바꿉니다. (세션 최대 수명 30일, #553) */
    private void familyStartedAgo(String family, Duration ago) {
        jdbc.update("UPDATE refresh_tokens SET family_started_at = now() - make_interval(secs => ?) WHERE family = ?",
                (double) ago.toSeconds(), family);
    }

    private OffsetDateTime familyStartedAt(String rawRefreshToken) {
        return stored(rawRefreshToken).getFamilyStartedAt();
    }

    private static long maxAgeSeconds(String setCookieHeader) {
        Matcher matcher = Pattern.compile("Max-Age=(\\d+)").matcher(setCookieHeader);
        assertThat(matcher.find()).as("Max-Age").isTrue();
        return Long.parseLong(matcher.group(1));
    }

    @Test
    @DisplayName("세션 최대 수명(30일)이 지난 family는 계속 접속해도 재발급이 401 INVALID_REFRESH_TOKEN, 쿠키 삭제 (#553)")
    void refreshRejectedAfterSessionLifetime() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        familyStartedAgo(stored(issued.refreshToken()).getFamily(), Duration.ofDays(30).plusMinutes(1));

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"INVALID_REFRESH_TOKEN\"");
        assertCookiesCleared(result);
    }

    @Test
    @DisplayName("상한 직전에 재발급하면 새 토큰 · 쿠키 만료가 상한을 넘지 않고, 시작 시각은 이어받는다 (#553)")
    void refreshNearLimitIsCapped() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        familyStartedAgo(stored(issued.refreshToken()).getFamily(), Duration.ofDays(28));
        OffsetDateTime startedAt = familyStartedAt(issued.refreshToken());

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        String next = cookieValue(setCookie(result, AuthCookies.REFRESH_TOKEN));
        assertThat(familyStartedAt(next)).isEqualTo(startedAt);
        assertThat(stored(next).getExpiresAt()).as("7일이 아니라 상한까지").isEqualTo(startedAt.plusDays(30));
        long twoDays = Duration.ofDays(2).toSeconds();
        assertThat(maxAgeSeconds(setCookie(result, AuthCookies.REFRESH_TOKEN))).isBetween(twoDays - 60, twoDays);
        assertThat(maxAgeSeconds(setCookie(result, AuthCookies.SESSION_HINT))).isBetween(twoDays - 60, twoDays);
    }

    @Test
    @DisplayName("유예 재시도로 받은 토큰도 만료가 상한을 넘지 않는다 (#553)")
    void graceRetryIsCapped() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        refresh(issued.refreshToken());
        revokedAgo(issued.refreshToken(), 10);
        familyStartedAgo(family, Duration.ofDays(29));
        OffsetDateTime startedAt = familyStartedAt(issued.refreshToken());

        MvcResult retried = refresh(issued.refreshToken());

        assertThat(retried.getResponse().getStatus()).isEqualTo(204);
        String next = cookieValue(setCookie(retried, AuthCookies.REFRESH_TOKEN));
        assertThat(stored(next).getExpiresAt()).isEqualTo(startedAt.plusDays(30));
        assertThat(maxAgeSeconds(setCookie(retried, AuthCookies.REFRESH_TOKEN))).isLessThanOrEqualTo(Duration.ofDays(1).toSeconds());
    }

    @Test
    @DisplayName("상한이 지난 뒤에는 유예 재시도도 401 INVALID_REFRESH_TOKEN (#553)")
    void graceRetryRejectedAfterSessionLifetime() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        refresh(issued.refreshToken());
        revokedAgo(issued.refreshToken(), 10);
        familyStartedAgo(family, Duration.ofDays(31));

        MvcResult retried = refresh(issued.refreshToken());

        assertThat(retried.getResponse().getStatus()).isEqualTo(401);
        assertThat(retried.getResponse().getContentAsString()).contains("\"code\":\"INVALID_REFRESH_TOKEN\"");
        assertCookiesCleared(retried);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"아직 쓸 수 있는 토큰", "유예 시간 안의 옛 토큰"})
    @DisplayName("같은 토큰으로 재발급이 동시에 두 번 와도 둘 다 성공하고, 살아 있는 토큰은 하나만 남는다")
    void concurrentRefreshKeepsSession(String state) throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        if (state.startsWith("유예")) {
            tokenUseCase.refresh(issued.refreshToken());
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<IssuedTokens>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(executor.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return tokenUseCase.refresh(issued.refreshToken());
                }));
            }
            start.countDown();
            List<String> issuedTokens = new ArrayList<>();
            for (Future<IssuedTokens> result : results) {
                issuedTokens.add(result.get(20, TimeUnit.SECONDS).refreshToken());
            }

            List<String> active = activeTokenHashes(family);
            assertThat(active).hasSize(1);
            assertThat(issuedTokens.stream().map(raw -> new RawRefreshToken(raw).hash())).contains(active.getFirst());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("만료된 토큰은 401 INVALID_REFRESH_TOKEN, 쿠키 삭제")
    void expiredToken() throws Exception {
        RawRefreshToken raw = RawRefreshToken.generate();
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, family, expires_at) VALUES (?, ?, 'family-x', now() - interval '1 minute')",
                userId, raw.hash());

        MvcResult result = refresh(raw.value());

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"INVALID_REFRESH_TOKEN\"");
        assertCookiesCleared(result);
    }

    @Test
    @DisplayName("쿠키가 없거나 DB에 없는 토큰이면 401 INVALID_REFRESH_TOKEN")
    void missingOrUnknownToken() throws Exception {
        assertThat(refresh(null).getResponse().getStatus()).isEqualTo(401);
        MvcResult unknown = refresh(RawRefreshToken.generate().value());
        assertThat(unknown.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknown.getResponse().getContentAsString()).contains("\"code\":\"INVALID_REFRESH_TOKEN\"");
    }

    @Test
    @DisplayName("정지된 회원은 재발급할 수 없고(401 ACCOUNT_UNAVAILABLE) 세션이 폐기된다")
    void suspendedUserCannotRefresh() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);
        String family = stored(issued.refreshToken()).getFamily();
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", userId);

        MvcResult result = refresh(issued.refreshToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"ACCOUNT_UNAVAILABLE\"");
        assertCookiesCleared(result);
        assertThat(familyRevokedAt(family)).doesNotContainNull();
    }

    @Test
    @DisplayName("로그아웃: 204 + 쿠키 삭제, 이 기기의 세션만 폐기되고 다른 기기는 그대로")
    void logoutRevokesOnlyThisDevice() throws Exception {
        IssuedTokens phone = tokenUseCase.issue(userId);
        IssuedTokens laptop = tokenUseCase.issue(userId);

        MvcResult result = mvc.perform(api(post("/api/v1/auth/logout")).with(csrf())
                        .cookie(new Cookie(AuthCookies.REFRESH_TOKEN, phone.refreshToken())))
                .andExpect(status().isNoContent())
                .andReturn();

        assertCookiesCleared(result);
        assertThat(refresh(phone.refreshToken()).getResponse().getStatus()).as("로그아웃한 기기").isEqualTo(401);
        assertThat(refresh(laptop.refreshToken()).getResponse().getStatus()).as("다른 기기").isEqualTo(204);
    }

    @Test
    @DisplayName("쿠키 없이 로그아웃해도 204 (여러 번 눌러도 안전)")
    void logoutWithoutCookie() throws Exception {
        mvc.perform(api(post("/api/v1/auth/logout")).with(csrf()))
                .andExpect(status().isNoContent());
    }

    private MvcResult logoutAll(IssuedTokens tokens) throws Exception {
        return mvc.perform(api(post("/api/v1/auth/logout-all")).with(csrf())
                        .cookie(new Cookie(AuthCookies.ACCESS_TOKEN, tokens.accessToken()),
                                new Cookie(AuthCookies.REFRESH_TOKEN, tokens.refreshToken())))
                .andReturn();
    }

    @Test
    @DisplayName("모든 기기에서 로그아웃: 204 + 이 기기 쿠키 삭제, 다른 기기의 재발급도 401")
    void logoutAllRevokesEveryDevice() throws Exception {
        IssuedTokens phone = tokenUseCase.issue(userId);
        IssuedTokens laptop = tokenUseCase.issue(userId);

        MvcResult result = logoutAll(phone);

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        assertCookiesCleared(result);
        assertThat(refresh(phone.refreshToken()).getResponse().getStatus()).as("요청한 기기").isEqualTo(401);
        assertThat(refresh(laptop.refreshToken()).getResponse().getStatus()).as("다른 기기").isEqualTo(401);
    }

    @Test
    @DisplayName("모든 기기에서 로그아웃은 다른 회원의 세션을 건드리지 않는다")
    void logoutAllKeepsOtherUsers() throws Exception {
        long otherId = jdbc.queryForObject("INSERT INTO users (username) VALUES ('minjun') RETURNING id", Long.class);
        IssuedTokens mine = tokenUseCase.issue(userId);
        IssuedTokens others = tokenUseCase.issue(otherId);

        assertThat(logoutAll(mine).getResponse().getStatus()).isEqualTo(204);

        assertThat(refresh(others.refreshToken()).getResponse().getStatus()).isEqualTo(204);
    }

    @Test
    @DisplayName("모든 기기에서 로그아웃: 비로그인은 401, CSRF 헤더가 없으면 403")
    void logoutAllRequiresLoginAndCsrf() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);

        mvc.perform(api(post("/api/v1/auth/logout-all")).with(csrf())
                        .cookie(new Cookie(AuthCookies.REFRESH_TOKEN, issued.refreshToken())))
                .andExpect(status().isUnauthorized());
        mvc.perform(api(post("/api/v1/auth/logout-all"))
                        .cookie(new Cookie(AuthCookies.ACCESS_TOKEN, issued.accessToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        assertThat(refresh(issued.refreshToken()).getResponse().getStatus()).as("세션은 그대로").isEqualTo(204);
    }

    @Test
    @DisplayName("재발급도 CSRF 헤더가 없으면 403 INVALID_CSRF_TOKEN")
    void refreshRequiresCsrf() throws Exception {
        IssuedTokens issued = tokenUseCase.issue(userId);

        mvc.perform(api(post("/api/v1/auth/refresh")).cookie(new Cookie(AuthCookies.REFRESH_TOKEN, issued.refreshToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
    }

    @Test
    @DisplayName("같은 토큰을 동시에 폐기하려 해도 한 번만 성공한다 (동시 재발급 시 둘 다 새 토큰을 받지 못함)")
    void revokeIfActiveOnlyOnce() {
        IssuedTokens issued = tokenUseCase.issue(userId);
        Long tokenId = stored(issued.refreshToken()).getId();
        OffsetDateTime now = OffsetDateTime.now();

        assertThat(refreshTokens.revokeIfActive(tokenId, now)).isTrue();
        assertThat(refreshTokens.revokeIfActive(tokenId, now)).isFalse();
    }
}
