package com.pickong.place.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /me/map-categories (#295): 실제 보안 필터, place_categories.default_chip_position과
 * user_map_category_settings 테이블 · SQL을 함께 확인합니다. 테스트마다 롤백합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MapCategoryIntegrationTest {

    private static final String PATH = "/api/v1/me/map-categories";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;

    @BeforeEach
    void setUp() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, me);
    }

    @Test
    @DisplayName("저장 전에는 place_categories의 기본 칩 7개를 순서대로 주고, 행을 만들지 않는다")
    void defaults() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories").value(contains(
                        "CAFE", "RESTAURANT", "SHOP", "PARK", "PHOTO_SPOT", "EXHIBITION", "STREET")));

        assertThat(count()).isZero();
    }

    @Test
    @DisplayName("저장한 설정은 보이는 카테고리만 position 순서대로")
    void saved() throws Exception {
        insert("STATION", true, 0);
        insert("CAFE", false, 1);
        insert("ETC", true, 2);
        insert("PARK", true, 3);

        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories").value(contains("STATION", "ETC", "PARK")));
    }

    @Test
    @DisplayName("모두 숨겼으면 기본값이 아니라 빈 목록")
    void allHidden() throws Exception {
        insert("CAFE", false, 0);
        insert("RESTAURANT", false, 1);

        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories").isEmpty());
    }

    @Test
    @DisplayName("다른 회원의 설정은 섞이지 않는다")
    void onlyMine() throws Exception {
        long other = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class,
                "o" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        jdbc.update("INSERT INTO user_map_category_settings (user_id, category, is_visible, position) VALUES (?, 'ETC', TRUE, 0)",
                other);

        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0]").value("CAFE"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void unauthenticated() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("한 회원 안에서 같은 순서는 커밋 때 거부된다 (DEFERRABLE UNIQUE)")
    void positionUniqueIsDeferred() {
        insert("CAFE", true, 0);
        // 지연 제약이라 문장 단위로는 통과하고, 커밋 전에 확인하면 위반입니다.
        insert("PARK", true, 0);
        assertThatThrownBy(() -> jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insert(String category, boolean visible, int position) {
        jdbc.update("INSERT INTO user_map_category_settings (user_id, category, is_visible, position) VALUES (?, ?, ?, ?)",
                me, category, visible, position);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM user_map_category_settings WHERE user_id = ?", Integer.class, me);
    }

    private UsernamePasswordAuthenticationToken member() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
