package com.pickong.place.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 같은 회원의 PUT /me/map-categories가 동시에 와도 기본 키 · 순서 UNIQUE 충돌이나 교착 없이 모두 성공하고,
 * 마지막에 커밋된 한 요청의 설정으로 일관되게 남는지 확인합니다 (#296).
 * <p>요청마다 커밋해야 하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MapCategoryConcurrentSaveIntegrationTest {

    private static final String PATH = "/api/v1/me/map-categories";

    /** 순서가 서로 반대인 요청들이라, 섞여 저장되면 보이는 칩 · 순서가 어느 요청과도 다르게 됩니다. */
    private static final List<List<String>> REQUESTS = List.of(
            List.of("CAFE", "PARK", "ETC"),
            List.of("ETC", "PARK", "CAFE"),
            List.of("STATION", "SHOP"),
            List.of("SHOP", "STATION", "CAFE", "PARK"));

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;

    @BeforeEach
    void setUp() {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, me);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM user_map_category_settings WHERE user_id = ?", me);
        jdbc.update("DELETE FROM user_terms_agreements WHERE user_id = ?", me);
        jdbc.update("DELETE FROM users WHERE id = ?", me);
    }

    @Test
    @DisplayName("동시에 저장해도 모두 200이고, 저장된 설정은 보낸 요청 중 하나와 정확히 같다")
    void concurrentReplace() throws Exception {
        int rounds = 3;
        ExecutorService pool = Executors.newFixedThreadPool(REQUESTS.size());
        try {
            for (int round = 0; round < rounds; round++) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (List<String> categories : REQUESTS) {
                    results.add(pool.submit(() -> {
                        start.await();
                        return mvc.perform(put(PATH).servletPath("/api/v1").with(authentication(member())).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON).content(body(categories)))
                                .andReturn().getResponse().getStatus();
                    }));
                }
                start.countDown();
                for (Future<Integer> result : results) {
                    assertThat(result.get(30, TimeUnit.SECONDS)).isEqualTo(200);
                }

                assertThat(REQUESTS).contains(visible());
                int categories = jdbc.queryForObject("SELECT count(*) FROM place_categories", Integer.class);
                assertThat(jdbc.queryForObject("SELECT count(DISTINCT position) FROM user_map_category_settings WHERE user_id = ?",
                        Integer.class, me)).isEqualTo(categories);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private List<String> visible() {
        return jdbc.queryForList("""
                SELECT category FROM user_map_category_settings
                 WHERE user_id = ? AND is_visible ORDER BY position
                """, String.class, me);
    }

    private static String body(List<String> categories) {
        return "{\"categories\":[" + String.join(",", categories.stream().map(c -> "\"" + c + "\"").toList()) + "]}";
    }

    private UsernamePasswordAuthenticationToken member() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
