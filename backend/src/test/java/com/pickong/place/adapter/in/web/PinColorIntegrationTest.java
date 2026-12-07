package com.pickong.place.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET/PUT /me/pin-colors: 실제 보안 필터, V35 테이블(place_categories · user_*_pin_colors)과 SQL을 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PinColorIntegrationTest {

    private static final String PATH = "/api/v1/me/pin-colors";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;

    @BeforeEach
    void setUp() {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, me);
    }

    @Test
    @DisplayName("저장 전에는 기본 색: 저장 핀 LIME · GRAY, 카테고리 핀은 place_categories의 기본 색 10개")
    void defaults() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.WANT_TO_GO").value("LIME"))
                .andExpect(jsonPath("$.saved.VISITED").value("GRAY"))
                .andExpect(jsonPath("$.system", aMapWithSize(10)))
                .andExpect(jsonPath("$.system.RESTAURANT").value("ORANGE"))
                .andExpect(jsonPath("$.system.CAFE").value("BROWN"));
    }

    @Test
    @DisplayName("회색(GRAY)과 기존 흰색(WHITE)을 저장 핀 색으로 저장할 수 있다 (DB CHECK 포함)")
    void savesGrayAndWhite() throws Exception {
        mvc.perform(put(PATH).servletPath("/api/v1").with(authentication(member())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"saved\":{\"WANT_TO_GO\":\"GRAY\",\"VISITED\":\"WHITE\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.WANT_TO_GO").value("GRAY"))
                .andExpect(jsonPath("$.saved.VISITED").value("WHITE"));
        assertThat(count("user_saved_pin_colors")).isEqualTo(2);
    }

    @Test
    @DisplayName("PUT은 보낸 쪽만 바꾸고 전체 설정을 돌려준다")
    void updateOnlySentSide() throws Exception {
        mvc.perform(put(PATH).servletPath("/api/v1").with(authentication(member())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"saved\":{\"WANT_TO_GO\":\"ROSE\",\"VISITED\":\"INK\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.WANT_TO_GO").value("ROSE"))
                .andExpect(jsonPath("$.saved.VISITED").value("INK"))
                .andExpect(jsonPath("$.system.CAFE").value("BROWN"));
        // 저장 핀만 보냈으므로 카테고리 핀 행은 만들지 않습니다.
        assertThat(count("user_saved_pin_colors")).isEqualTo(2);
        assertThat(count("user_category_pin_colors")).isZero();

        String system = """
                {"system":{"CAFE":"TEAL","RESTAURANT":"ORANGE","PHOTO_SPOT":"MAGENTA","SHOP":"PINK","EXHIBITION":"PURPLE",
                 "STREET":"SLATE","PARK":"GREEN","ATTRACTION":"TEAL","STATION":"INDIGO","ETC":"GRAY"}}
                """;
        mvc.perform(put(PATH).servletPath("/api/v1").with(authentication(member())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(system))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.system.CAFE").value("TEAL"))
                .andExpect(jsonPath("$.saved.WANT_TO_GO").value("ROSE"));

        mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(member())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.system.CAFE").value("TEAL"))
                .andExpect(jsonPath("$.saved.VISITED").value("INK"));
    }

    @Test
    @DisplayName("잘못된 설정은 400 INVALID_PIN_COLORS")
    void invalid() throws Exception {
        for (String body : List.of("{}", "{\"saved\":{\"WANT_TO_GO\":\"PURPLE\",\"VISITED\":\"INK\"}}", "{\"system\":{\"CAFE\":\"TEAL\"}}")) {
            mvc.perform(put(PATH).servletPath("/api/v1").with(authentication(member())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_PIN_COLORS"));
        }
        assertThat(count("user_saved_pin_colors") + count("user_category_pin_colors")).isZero();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, me);
    }

    private UsernamePasswordAuthenticationToken member() {
        return new UsernamePasswordAuthenticationToken(
                new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
