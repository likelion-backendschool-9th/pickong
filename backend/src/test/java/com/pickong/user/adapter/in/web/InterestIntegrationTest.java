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
import java.util.List;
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

/** GET /interests, GET · PUT /me/interests 통합 테스트 (#595). 실제 PostgreSQL · 보안 필터 · 쿠키를 그대로 거침 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InterestIntegrationTest {

    private static final String MY_PATH = "/api/v1/me/interests";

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
        jdbc.update("DELETE FROM users"); // user_interests는 ON DELETE CASCADE로 같이 지워짐
        me = jdbc.queryForObject("INSERT INTO users (username) VALUES ('interestuser') RETURNING id", Long.class);
        access = new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(me).accessToken());
    }

    private ResultActions putInterests(String json) throws Exception {
        return mvc.perform(put(MY_PATH).servletPath("/api/v1").with(csrf()).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private List<String> storedCodes() {
        return jdbc.queryForList("SELECT code FROM user_interests WHERE user_id = ?", String.class, me);
    }

    @Test
    @DisplayName("GET /interests: 로그인 없이 묶음 4개를 순서 · 개수 규칙 · 짝 카테고리와 함께 준다")
    void catalogIsPublic() throws Exception {
        mvc.perform(get("/api/v1/interests").servletPath("/api/v1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups.length()").value(4))
                .andExpect(jsonPath("$.groups[0].group").value("PLACE"))
                .andExpect(jsonPath("$.groups[0].min").value(1))
                .andExpect(jsonPath("$.groups[0].max").value(3))
                .andExpect(jsonPath("$.groups[0].items.length()").value(10))
                .andExpect(jsonPath("$.groups[0].items[0].code").value("CAFE_TOUR"))
                .andExpect(jsonPath("$.groups[0].items[0].label").value("카페 투어"))
                .andExpect(jsonPath("$.groups[0].items[0].category").value("CAFE"))
                .andExpect(jsonPath("$.groups[1].group").value("MOOD"))
                .andExpect(jsonPath("$.groups[1].min").value(0))
                .andExpect(jsonPath("$.groups[1].items[0].category").isEmpty());
    }

    @Test
    @DisplayName("GET /me/interests: 고른 적 없는 기존 회원은 []이고, 로그인 없으면 401")
    void emptyForExistingMember() throws Exception {
        mvc.perform(get(MY_PATH).servletPath("/api/v1").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interests.length()").value(0));
        mvc.perform(get(MY_PATH).servletPath("/api/v1")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("PUT /me/interests: 통째로 바꾸고 목록 순서로 돌려주며, 다시 조회해도 같다")
    void replace() throws Exception {
        putInterests("{\"interests\":[\"SOLO\",\"CAFE_TOUR\"]}").andExpect(status().isOk());
        putInterests("{\"interests\":[\"WITH_PET\",\"PARK_NATURE\",\"CAFE_TOUR\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interests[0]").value("CAFE_TOUR"))
                .andExpect(jsonPath("$.interests[1]").value("PARK_NATURE"))
                .andExpect(jsonPath("$.interests[2]").value("WITH_PET"));

        assertThat(storedCodes()).containsExactlyInAnyOrder("CAFE_TOUR", "PARK_NATURE", "WITH_PET");
        mvc.perform(get(MY_PATH).servletPath("/api/v1").cookie(access))
                .andExpect(jsonPath("$.interests.length()").value(3));
    }

    @Test
    @DisplayName("PUT /me/interests 오류: 장소 취향을 비우면 INTEREST_COUNT_OUT_OF_RANGE, 모르는 코드는 INVALID_INTEREST이고 기존 값은 그대로")
    void invalidKeepsPrevious() throws Exception {
        putInterests("{\"interests\":[\"CAFE_TOUR\"]}").andExpect(status().isOk());

        putInterests("{\"interests\":[\"SOLO\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INTEREST_COUNT_OUT_OF_RANGE"));
        putInterests("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INTEREST_COUNT_OUT_OF_RANGE"));
        putInterests("{\"interests\":[\"CAFE_TOUR\",\"NOPE\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INTEREST"));

        assertThat(storedCodes()).containsExactly("CAFE_TOUR");
    }

    @Test
    @DisplayName("PUT /me/interests: CSRF 헤더가 없으면 403")
    void csrfRequired() throws Exception {
        mvc.perform(put(MY_PATH).servletPath("/api/v1").cookie(access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interests\":[\"CAFE_TOUR\"]}"))
                .andExpect(status().isForbidden());
    }
}
