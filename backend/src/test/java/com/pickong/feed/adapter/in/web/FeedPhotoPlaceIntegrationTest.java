package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시물 사진별 장소 (#214)를 실제 DB로 확인함
 * 요청 photos: [{mediaFileId, placeId}] → feed_photos.place_id + feed_places(중복 없이), 응답 photos[].placeId,
 * 연결할 수 없는 장소(없음 · 삭제 · 남의 비공개) 404, 형식 오류 400, 예전 mediaFileIds 호환, 수정
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedPhotoPlaceIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
    }

    @Test
    @DisplayName("작성: 사진마다 장소가 저장되고, 같은 장소를 두 사진에 붙여도 게시물 장소는 한 번만, 응답도 사진별 장소 그대로")
    void createWithPhotoPlaces() throws Exception {
        long cafe = insertPlace("PUBLIC", null, false);
        long park = insertPlace("PUBLIC", null, false);
        long p0 = media(me);
        long p1 = media(me);
        long p2 = media(me);
        long p3 = media(me);

        String body = create(me, photo(p0, cafe), photo(p1, null), photo(p2, park), photo(p3, cafe))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(body, "$.id"));
        flush();

        assertThat(jdbc.queryForList("SELECT place_id FROM feed_photos WHERE feed_id = ? ORDER BY sort_order", Long.class, feed))
                .containsExactly(cafe, null, park, cafe);
        assertThat(jdbc.queryForList("SELECT place_id FROM feed_places WHERE feed_id = ?", Long.class, feed))
                .containsExactlyInAnyOrder(cafe, park);
        assertThat(JsonPath.<List<String>>read(body, "$.photos[*].placeId"))
                .containsExactly(publicIdOf(cafe), null, publicIdOf(park), publicIdOf(cafe));
    }

    @Test
    @DisplayName("연결할 수 없는 장소: 없는 장소 · 삭제된 장소 · 남의 비공개 장소는 모두 404 PLACE_NOT_FOUND, 게시물도 안 남음")
    void unlinkablePlaces() throws Exception {
        long deleted = insertPlace("PUBLIC", null, true);
        long othersPrivate = insertPlace("PRIVATE", other, false);

        for (String placeId : List.of(UUID.randomUUID().toString(), publicIdOf(deleted), publicIdOf(othersPrivate))) {
            mvc.perform(as(me, post("/api/v1/feeds")).contentType(MediaType.APPLICATION_JSON)
                            .content(body(List.of("{\"mediaFileId\":" + media(me) + ",\"placeId\":\"" + placeId + "\"}"))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
        }
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feeds WHERE user_id = ?", Long.class, me)).isZero();
    }

    @Test
    @DisplayName("내 비공개 장소(내 장소)를 공개 글에 붙이면 게시물 공개 범위를 따라 다른 사람에게도 그 장소가 보임 (#312)")
    void ownPrivatePlace() throws Exception {
        long mine = insertPlace("PRIVATE", me, false);

        String body = create(me, photo(media(me), mine)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String feed = JsonPath.read(body, "$.id");
        flush();

        String mySight = body(as(me, get("/api/v1/feeds/" + feed)));
        String otherSight = body(as(other, get("/api/v1/feeds/" + feed)));
        assertThat(JsonPath.<List<String>>read(mySight, "$.photos[*].placeId")).containsExactly(publicIdOf(mine));
        assertThat(JsonPath.<List<String>>read(otherSight, "$.photos[*].placeId")).containsExactly(publicIdOf(mine));
        assertThat(JsonPath.<List<String>>read(otherSight, "$.places[*].id")).containsExactly(publicIdOf(mine));
    }

    @Test
    @DisplayName("요청 검증: 장소 id 형식 오류 · 사진 id 없음이면 400")
    void invalidRequests() throws Exception {
        long photo = media(me);
        send(me, post("/api/v1/feeds"), body(List.of("{\"mediaFileId\":" + photo + ",\"placeId\":\"not-a-uuid\"}")))
                .andExpect(status().isBadRequest());
        send(me, post("/api/v1/feeds"), body(List.of("{\"mediaFileId\":null,\"placeId\":null}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("photos와 mediaFileIds를 함께 보내면 작성 · 수정 모두 400 INVALID_INPUT, 수정은 기존 사진 장소가 그대로 남음")
    void photosAndLegacyIdsTogether() throws Exception {
        long cafe = insertPlace("PUBLIC", null, false);
        long photo = media(me);
        // 두 형식을 같이 보내면 photos만 쓰고 mediaFileIds를 조용히 버리지 않게 요청 단계에서 막아야 함
        String both = "{\"content\":\"본문\",\"visibility\":\"PUBLIC\",\"photos\":[" + photo(photo, null)
                + "],\"mediaFileIds\":[" + photo + "]}";

        send(me, post("/api/v1/feeds"), both)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(create(me, photo(photo, cafe)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id"));
        flush();

        send(me, put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)), both)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        flush();
        // 막힌 수정은 아무것도 바꾸지 않아야 함
        assertThat(jdbc.queryForList("SELECT place_id FROM feed_photos WHERE feed_id = ?", Long.class, feed)).containsExactly(cafe);
    }

    @Test
    @DisplayName("예전 형식 mediaFileIds만 보내도 장소 없이 그대로 올라감 (프론트가 바뀌기 전 호환)")
    void legacyMediaFileIds() throws Exception {
        long photo = media(me);

        String body = send(me, post("/api/v1/feeds"), "{\"content\":\"본문\",\"visibility\":\"PUBLIC\",\"mediaFileIds\":[" + photo + "]}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$.photos[*].placeId")).containsExactly((String) null);
    }

    @Test
    @DisplayName("수정: 사진별 장소를 통째로 바꾸고, 그새 삭제된 장소를 다시 보내면 404 (빼고 보내야 저장됨)")
    void updatePhotoPlaces() throws Exception {
        long cafe = insertPlace("PUBLIC", null, false);
        long park = insertPlace("PUBLIC", null, false);
        long photo = media(me);
        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(create(me, photo(photo, cafe)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id"));
        flush();

        send(me, put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)), body(List.of(photo(photo, park)))).andExpect(status().isOk());
        flush();
        assertThat(jdbc.queryForList("SELECT place_id FROM feed_photos WHERE feed_id = ?", Long.class, feed)).containsExactly(park);
        assertThat(jdbc.queryForList("SELECT place_id FROM feed_places WHERE feed_id = ?", Long.class, feed)).containsExactly(park);

        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", park);
        send(me, put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)), body(List.of(photo(photo, park))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
        send(me, put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)), body(List.of(photo(photo, null)))).andExpect(status().isOk());
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_places WHERE feed_id = ?", Long.class, feed)).isZero();
    }

    private String photo(long mediaId, Long placeId) {
        return "{\"mediaFileId\":" + mediaId + ",\"placeId\":" + (placeId == null ? "null" : "\"" + publicIdOf(placeId) + "\"") + "}";
    }

    private ResultActions create(long userId, String... photos) throws Exception {
        return send(userId, post("/api/v1/feeds"), body(List.of(photos)));
    }

    private ResultActions send(long userId, MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(as(userId, request).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(List<String> photos) {
        return "{\"content\":\"사진 게시물\",\"visibility\":\"PUBLIC\",\"photos\":[" + String.join(",", new ArrayList<>(photos)) + "]}";
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 INSERT · DELETE를 JDBC로 읽기 전에 내보냄
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private long insertPlace(String visibility, Long ownerId, boolean deleted) {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility, owner_id, deleted_at)
                VALUES ('장소', ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'CUSTOM', ?, ?, CASE WHEN ? THEN now() END)
                RETURNING id
                """, Long.class, visibility, ownerId, deleted);
    }

    private String publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, placeId);
    }

    private long media(long owner) {
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, ?) RETURNING id",
                Long.class, owner, "feeds/" + UUID.randomUUID() + ".jpg", "https://cdn.example/" + UUID.randomUUID() + ".jpg");
    }

    private long insertUser() {
        String username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf()).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
