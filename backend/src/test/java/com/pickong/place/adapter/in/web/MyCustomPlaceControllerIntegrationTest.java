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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GET /me/places} 직접 등록한 장소 목록 (#506). 실제 PostgreSQL · 보안 필터를 거쳐
 * 내 소유 · CUSTOM · 삭제되지 않은 장소만 최신순으로 나오는지 확인합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MyCustomPlaceControllerIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("내 CUSTOM 장소만 최신순으로 나오고, 남의 장소 · 삭제된 장소 · SYSTEM 장소는 빠진다")
    void listsOnlyMyLiveCustomPlacesNewestFirst() throws Exception {
        long me = user();
        long other = user();
        custom(me, "내 장소 오래된", "2026-12-01T10:00:00Z", false);
        custom(me, "내 장소 최근", "2026-12-03T10:00:00Z", false);
        custom(me, "내 장소 중간", "2026-12-02T10:00:00Z", false);
        custom(me, "내 장소 삭제됨", "2026-12-04T10:00:00Z", true);
        custom(other, "남의 장소", "2026-12-05T10:00:00Z", false);
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES ('SYSTEM', '내가 제보한 공개 장소', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC', ?)
                """, me);

        mvc.perform(list().with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", Matchers.contains("내 장소 최근", "내 장소 중간", "내 장소 오래된")));
    }

    @Test
    @DisplayName("만든 시각이 같으면 나중에 만든(id가 큰) 장소가 먼저 나온다")
    void sameCreatedAtOrdersByIdDesc() throws Exception {
        long me = user();
        custom(me, "먼저 만든 장소", "2026-12-01T10:00:00Z", false);
        custom(me, "나중에 만든 장소", "2026-12-01T10:00:00Z", false);

        mvc.perform(list().with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", Matchers.contains("나중에 만든 장소", "먼저 만든 장소")));
    }

    @Test
    @DisplayName("응답은 프론트 PlaceDto 모양이다 (공개 id, 좌표, isCustom true, 비공개, 영업시간 null)")
    void responseMatchesPlaceDto() throws Exception {
        long me = user();
        UUID publicId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO places (public_id, source_type, name, address, region, location, category, description, visibility, owner_id)
                VALUES (?, 'CUSTOM', '우리 동네 벤치', '서울 마포구 연남동 1', '연남동',
                        ST_SetSRID(ST_MakePoint(126.9254, 37.5628), 4326)::geography, 'PARK', '노을 보기 좋은 곳', 'PRIVATE', ?)
                """, publicId, me);

        mvc.perform(list().with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(publicId.toString()))
                .andExpect(jsonPath("$[0].name").value("우리 동네 벤치"))
                .andExpect(jsonPath("$[0].address").value("서울 마포구 연남동 1"))
                .andExpect(jsonPath("$[0].region").value("연남동"))
                .andExpect(jsonPath("$[0].lat").value(Matchers.closeTo(37.5628, 1e-6)))
                .andExpect(jsonPath("$[0].lng").value(Matchers.closeTo(126.9254, 1e-6)))
                .andExpect(jsonPath("$[0].category").value("PARK"))
                .andExpect(jsonPath("$[0].isCustom").value(true))
                .andExpect(jsonPath("$[0].visibility").value("PRIVATE"))
                .andExpect(jsonPath("$[0].description").value("노을 보기 좋은 곳"))
                .andExpect(jsonPath("$[0].imageUrl").value(Matchers.nullValue()))
                .andExpect(jsonPath("$[0].businessHours").value(Matchers.nullValue()));
    }

    @Test
    @DisplayName("남이 공유한 장소를 가져와 만든 복제본(#509)도 내 장소로 나오고, 원본은 나오지 않는다")
    void includesCopiedPlaces() throws Exception {
        long me = user();
        long other = user();
        long original = custom(other, "친구의 장소", "2026-12-01T10:00:00Z", false);
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id, copied_from_place_id)
                VALUES ('CUSTOM', '친구의 장소', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PRIVATE', ?, ?)
                """, me, original);

        mvc.perform(list().with(authentication(member(me))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(Matchers.not(publicIdOf(original).toString())));
    }

    @Test
    @DisplayName("직접 등록한 장소가 없으면 빈 배열")
    void emptyWhenNone() throws Exception {
        mvc.perform(list().with(authentication(member(user()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(list()).andExpect(status().isUnauthorized());
    }

    private static MockHttpServletRequestBuilder list() {
        return get("/api/v1/me/places").servletPath("/api/v1");
    }

    private long user() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long custom(long ownerId, String name, String createdAt, boolean deleted) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id, created_at, deleted_at)
                VALUES ('CUSTOM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PRIVATE', ?,
                        CAST(? AS timestamptz), CASE WHEN ? THEN now() END)
                RETURNING id
                """, Long.class, name, ownerId, createdAt, deleted);
    }

    private UUID publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id FROM places WHERE id = ?", UUID.class, placeId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
