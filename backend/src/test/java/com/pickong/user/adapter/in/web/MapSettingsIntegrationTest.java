package com.pickong.user.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** GET · PATCH /me/map-settings 통합 테스트 (#147). 실제 PostgreSQL(V41) · 보안 필터 · 쿠키를 그대로 거칩니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MapSettingsIntegrationTest {

    private static final String PATH = "/api/v1/me/map-settings";
    private static final String NOTIFICATION_PATH = "/api/v1/me/notification-settings";
    private static final String PRIVATE = "{\"mapVisibility\":\"PRIVATE\"}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TokenUseCase tokenUseCase;

    private long me;
    private Cookie access;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM user_terms_agreements");
        jdbc.update("DELETE FROM user_social_accounts");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM users"); // user_settings는 ON DELETE CASCADE로 같이 지워짐
        me = jdbc.queryForObject("INSERT INTO users (username) VALUES ('mapuser') RETURNING id", Long.class);
        access = new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(me).accessToken());
    }

    private ResultActions getSettings() throws Exception {
        return mvc.perform(get(PATH).servletPath("/api/v1").cookie(access));
    }

    private ResultActions patchSettings(String json) throws Exception {
        return mvc.perform(patch(PATH).servletPath("/api/v1").with(csrf()).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM user_settings WHERE user_id = ?", Integer.class, me);
    }

    private String storedVisibility() {
        return jdbc.queryForObject("SELECT map_visibility FROM user_settings WHERE user_id = ?", String.class, me);
    }

    // ── GET ────────────────────────────────────────────────

    @Test
    @DisplayName("GET: 저장한 적이 없으면 기본값 PUBLIC이고 행을 만들지 않는다")
    void defaults() throws Exception {
        getSettings()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mapVisibility").value("PUBLIC"));

        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("GET · PATCH: 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1")).andExpect(status().isUnauthorized());
        mvc.perform(patch(PATH).servletPath("/api/v1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(PRIVATE))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET: 알림 설정만 저장한 회원(지도 설정 저장 전)도 기본값 PUBLIC")
    void defaultsWhenOnlyNotificationSaved() throws Exception {
        saveNotificationSettings();

        getSettings()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mapVisibility").value("PUBLIC"));
    }

    // ── PATCH ──────────────────────────────────────────────

    @Test
    @DisplayName("PATCH: 처음 저장하면 행을 만들고, 저장한 값을 돌려주며, 다시 읽어도 같다")
    void saveFirstTime() throws Exception {
        patchSettings(PRIVATE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mapVisibility").value("PRIVATE"));

        getSettings().andExpect(jsonPath("$.mapVisibility").value("PRIVATE"));
        assertThat(rows()).isOne();
        assertThat(storedVisibility()).isEqualTo("PRIVATE");
    }

    @Test
    @DisplayName("PATCH: 다시 PUBLIC으로 바꾸면 같은 행이 바뀐다")
    void updateExisting() throws Exception {
        patchSettings(PRIVATE).andExpect(status().isOk());

        patchSettings("{\"mapVisibility\":\"PUBLIC\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mapVisibility").value("PUBLIC"));

        getSettings().andExpect(jsonPath("$.mapVisibility").value("PUBLIC"));
        assertThat(rows()).isOne();
    }

    @Test
    @DisplayName("PATCH: 지도 설정을 바꿔도 같은 행의 알림 설정은 그대로다")
    void keepsNotificationSettings() throws Exception {
        saveNotificationSettings();

        patchSettings(PRIVATE).andExpect(status().isOk());

        mvc.perform(get(NOTIFICATION_PATH).servletPath("/api/v1").cookie(access))
                .andExpect(jsonPath("$.pushEnabled").value(false))
                .andExpect(jsonPath("$.items.like").value(false));
    }

    @Test
    @DisplayName("PUT 알림 설정: 알림 설정을 바꿔도 같은 행의 지도 설정은 그대로다")
    void notificationUpdateKeepsMapSettings() throws Exception {
        patchSettings(PRIVATE).andExpect(status().isOk());

        saveNotificationSettings();

        getSettings().andExpect(jsonPath("$.mapVisibility").value("PRIVATE"));
        assertThat(rows()).isOne();
    }

    @Test
    @DisplayName("PATCH: 처음 저장하는 요청이 동시에 와도 모두 성공하고 행은 하나다")
    void concurrentFirstSave() throws Exception {
        int requests = 8;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                Callable<Integer> call = () -> {
                    start.await();
                    return patchSettings(PRIVATE).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(rows()).isOne();
    }

    // ── PATCH: 잘못된 입력 ─────────────────────────────────────

    @Test
    @DisplayName("PATCH: 값이 빠졌거나 PUBLIC · PRIVATE가 아니면 400 INVALID_INPUT이고 아무것도 저장하지 않는다")
    void invalidValue() throws Exception {
        for (String body : List.of(
                "{}",
                "{\"mapVisibility\":null}",
                "{\"mapVisibility\":\"private\"}",
                "{\"mapVisibility\":\"FOLLOWERS\"}",
                "{\"mapVisibility\":\"\"}",
                "{\"mapVisibility\":1}",
                "{\"mapVisibility\":true}")) {
            patchSettings(body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("DB: map_visibility에는 PUBLIC · PRIVATE만 들어간다 (CHECK 제약)")
    void checkConstraint() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO user_settings (user_id, map_visibility) VALUES (?, 'FOLLOWERS')", me))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** 알림 설정을 기본값과 다르게 저장합니다 (푸시 · 좋아요 끔) */
    private void saveNotificationSettings() throws Exception {
        mvc.perform(put(NOTIFICATION_PATH).servletPath("/api/v1").with(csrf()).cookie(access)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"pushEnabled":false,
                                 "items":{"like":false,"comment":true,"follow":true,"message":true,"planReminder":true}}
                                """))
                .andExpect(status().isOk());
    }
}
