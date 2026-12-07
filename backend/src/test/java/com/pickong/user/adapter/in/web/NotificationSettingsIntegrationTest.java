package com.pickong.user.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** GET · PUT /me/notification-settings 통합 테스트. 실제 PostgreSQL(V37) · 보안 필터 · 쿠키를 그대로 거칩니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationSettingsIntegrationTest {

    private static final String PATH = "/api/v1/me/notification-settings";

    /** 화면이 보내는 모양 그대로 (기본값에서 좋아요 · 일정 알림을 끔) */
    private static final String CHANGED = """
            {"pushEnabled":true,
             "items":{"like":false,"comment":true,"follow":true,"message":true,"planReminder":false}}
            """;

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
        me = jdbc.queryForObject("INSERT INTO users (username) VALUES ('seoyeon') RETURNING id", Long.class);
        access = new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(me).accessToken());
    }

    private ResultActions getSettings() throws Exception {
        return mvc.perform(get(PATH).servletPath("/api/v1").cookie(access));
    }

    private ResultActions putSettings(String json) throws Exception {
        return mvc.perform(put(PATH).servletPath("/api/v1").with(csrf()).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** CHANGED에 일정 알림 시각을 붙인 요청 */
    private static String withTime(String time) {
        return CHANGED.strip().replaceFirst("}$", ",\"planReminderTime\":" + java.util.regex.Matcher.quoteReplacement(time) + "}");
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM user_settings WHERE user_id = ?", Integer.class, me);
    }

    // ── GET ────────────────────────────────────────────────

    @Test
    @DisplayName("GET: 저장한 적이 없으면 기본값(모두 켬)이고 행을 만들지 않는다")
    void defaults() throws Exception {
        getSettings()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pushEnabled").value(true))
                .andExpect(jsonPath("$.items.like").value(true))
                .andExpect(jsonPath("$.items.comment").value(true))
                .andExpect(jsonPath("$.items.follow").value(true))
                .andExpect(jsonPath("$.items.message").value(true))
                .andExpect(jsonPath("$.items.planReminder").value(true))
                .andExpect(jsonPath("$.items.marketing").doesNotExist())
                .andExpect(jsonPath("$.planReminderTime.day").value("DAY_BEFORE"))
                .andExpect(jsonPath("$.planReminderTime.hour").value(20))
                .andExpect(jsonPath("$.quietHours").doesNotExist());

        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("GET · PUT: 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1")).andExpect(status().isUnauthorized());
        mvc.perform(put(PATH).servletPath("/api/v1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CHANGED))
                .andExpect(status().isUnauthorized());
    }

    // ── PUT ────────────────────────────────────────────────

    @Test
    @DisplayName("PUT: 처음 저장하면 행을 만들고, 저장한 값을 돌려주며, 다시 읽어도 같다")
    void saveFirstTime() throws Exception {
        putSettings(CHANGED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.like").value(false))
                .andExpect(jsonPath("$.items.planReminder").value(false));

        getSettings()
                .andExpect(jsonPath("$.pushEnabled").value(true))
                .andExpect(jsonPath("$.items.like").value(false))
                .andExpect(jsonPath("$.items.comment").value(true))
                .andExpect(jsonPath("$.items.planReminder").value(false));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT notification_feed_like, notification_comment, notification_plan_reminder FROM user_settings WHERE user_id = ?", me);
        assertThat(row).containsEntry("notification_feed_like", false)
                .containsEntry("notification_comment", true)
                .containsEntry("notification_plan_reminder", false);
    }

    @Test
    @DisplayName("PUT: 이미 저장한 설정을 다시 바꾸면 같은 행이 바뀐다")
    void updateExisting() throws Exception {
        putSettings(CHANGED).andExpect(status().isOk());

        putSettings("""
                {"pushEnabled":false,
                 "items":{"like":true,"comment":false,"follow":true,"message":false,"planReminder":true}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pushEnabled").value(false))
                .andExpect(jsonPath("$.items.message").value(false));

        getSettings()
                .andExpect(jsonPath("$.pushEnabled").value(false))
                .andExpect(jsonPath("$.items.like").value(true))
                .andExpect(jsonPath("$.items.comment").value(false))
                .andExpect(jsonPath("$.items.message").value(false));
        assertThat(rows()).isOne();
    }

    @Test
    @DisplayName("PUT: items.marketing을 보내도 무시하고 약관 동의 기록을 바꾸지 않는다 (마케팅은 /me/agreements)")
    void ignoresMarketing() throws Exception {
        putSettings("""
                {"pushEnabled":true,
                 "items":{"like":true,"comment":true,"follow":true,"message":true,"planReminder":true,"marketing":true}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.marketing").doesNotExist());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_terms_agreements WHERE user_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("PUT: 처음 저장하는 요청이 동시에 와도 둘 다 성공하고 행은 하나다")
    void concurrentFirstSave() throws Exception {
        int requests = 8;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                Callable<Integer> call = () -> {
                    start.await();
                    return putSettings(CHANGED).andReturn().getResponse().getStatus();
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

    @Test
    @DisplayName("PUT: 일정 알림 시각을 바꾸고, 시각을 보내지 않은 요청은 저장된 시각을 그대로 둔다 (#479)")
    void planReminderTime() throws Exception {
        putSettings(withTime("{\"day\":\"SAME_DAY\",\"hour\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planReminderTime.day").value("SAME_DAY"))
                .andExpect(jsonPath("$.planReminderTime.hour").value(8));

        putSettings(CHANGED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planReminderTime.day").value("SAME_DAY"))
                .andExpect(jsonPath("$.planReminderTime.hour").value(8));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT plan_reminder_day, plan_reminder_hour FROM user_settings WHERE user_id = ?", me);
        assertThat(row).containsEntry("plan_reminder_day", "SAME_DAY").containsEntry("plan_reminder_hour", 8);
    }

    @Test
    @DisplayName("PUT: 처음 저장하면서 시각을 보내지 않으면 기본 시각(전날 20시)")
    void planReminderTimeDefaultOnFirstSave() throws Exception {
        putSettings(CHANGED)
                .andExpect(jsonPath("$.planReminderTime.day").value("DAY_BEFORE"))
                .andExpect(jsonPath("$.planReminderTime.hour").value(20));
    }

    // ── PUT: 잘못된 입력 ───────────────────────────────────────

    @Test
    @DisplayName("PUT: 일정 알림 시각이 틀리면(모르는 날 · 6~23시 밖 · 정수 아님 · 문자열 · 빠진 값) 400 INVALID_INPUT")
    void invalidPlanReminderTime() throws Exception {
        for (String time : List.of(
                "{\"day\":\"NEXT_DAY\",\"hour\":20}",
                "{\"day\":\"DAY_BEFORE\",\"hour\":5}",
                "{\"day\":\"DAY_BEFORE\",\"hour\":24}",
                "{\"day\":\"DAY_BEFORE\",\"hour\":20.5}",
                "{\"day\":\"DAY_BEFORE\",\"hour\":\"20\"}",
                "{\"day\":\"DAY_BEFORE\"}",
                "{\"hour\":20}",
                "\"DAY_BEFORE 20\"")) {
            putSettings(withTime(time))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("PUT: 항목이 빠지면 400 INVALID_INPUT이고 아무것도 저장하지 않는다")
    void missingField() throws Exception {
        putSettings("""
                {"pushEnabled":true,
                 "items":{"like":true,"comment":true,"follow":true,"message":true}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        putSettings("{\"pushEnabled\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("PUT: 켜고 끄는 값이 true · false가 아니면(숫자 0 · 1, 문자열, null) 400 INVALID_INPUT")
    void nonBoolean() throws Exception {
        for (String value : List.of("0", "1", "\"true\"", "null")) {
            putSettings(CHANGED.replace("\"pushEnabled\":true", "\"pushEnabled\":" + value))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(rows()).isZero();
    }
}
