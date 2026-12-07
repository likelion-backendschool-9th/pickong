package com.pickong.place.adapter.in.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GET /places/search} (#430). 고정 경로가 장소 상세({@code GET /places/{placeId}}, savedplace)로 가지 않는지,
 * 보는 회원 기준(내가 만든 비공개 장소)과 복합 건물 범위(#264)가 HTTP까지 이어지는지 실제 컨텍스트로 확인합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MapPlaceSearchControllerIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("장소 상세 경로가 아니라 검색으로 가고, 내가 만든 비공개 장소는 찾고 남의 비공개 장소는 찾지 않는다")
    void searchRoutesToSearchWithViewer() throws Exception {
        long me = user();
        long other = user();
        place("누리검색 공개", "PUBLIC", null);
        place("누리검색 내 비공개", "PRIVATE", me);
        place("누리검색 남 비공개", "PRIVATE", other);

        mvc.perform(get("/api/v1/places/search").servletPath("/api/v1").param("q", "누리검색")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", Matchers.containsInAnyOrder("누리검색 공개", "누리검색 내 비공개")))
                .andExpect(jsonPath("$[?(@.name == '누리검색 내 비공개')].isCustom").value(true))
                .andExpect(jsonPath("$[?(@.name == '누리검색 공개')].isCustom").value(false));
    }

    @Test
    @DisplayName("address · bbox를 주면 그 복합 건물 안의 장소만 돌려준다 (#264)")
    void searchInsideBuilding() throws Exception {
        long me = user();
        placeAt("누리건물 안", "누리로 300", 131.0005, 10.0005);
        placeAt("누리건물 옆 건물", "누리로 302", 131.0005, 10.0005);
        placeAt("누리건물 멀리", "누리로 300", 131.0005, 10.0020);

        mvc.perform(get("/api/v1/places/search").servletPath("/api/v1").param("q", "누리건물")
                        .param("address", "누리로 300").param("bbox", "131.0000,10.0000,131.0010,10.0010")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", Matchers.contains("누리건물 안")));
    }

    @Test
    @DisplayName("HTTP로도 자음 한 글자는 200 빈 배열, 결과는 최대 20곳 (#432 · #521)")
    void singleConsonantAndLimit() throws Exception {
        long me = user();
        for (int i = 1; i <= 25; i++) {
            place("누리개수" + i, "PUBLIC", null);
        }

        mvc.perform(get("/api/v1/places/search").servletPath("/api/v1").param("q", "ㄴ")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/places/search").servletPath("/api/v1").param("q", "누리개수")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20));
    }

    @Test
    @DisplayName("로그인하지 않으면 401 (상세 경로의 400 INVALID_INPUT이 아님)")
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/v1/places/search").servletPath("/api/v1").param("q", "누리검색"))
                .andExpect(status().isUnauthorized());
    }

    private long user() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private void placeAt(String name, String address, double longitude, double latitude) {
        jdbc.update("""
                INSERT INTO places (source_type, name, address, location, category, visibility)
                VALUES ('SYSTEM', ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, 'CAFE', 'PUBLIC')
                """, name, address, longitude, latitude);
    }

    private void place(String name, String visibility, Long ownerId) {
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', ?, ?)
                """, ownerId == null ? "SYSTEM" : "CUSTOM", name, visibility, ownerId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
