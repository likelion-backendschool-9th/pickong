package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.FeedTestIds;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
 * 게시물 장소 카드 (#308)를 실제 DB로 확인함
 * 요청 sections: [{placeId, content, mediaFileIds}] + splitContent → feed_sections · feed_photos.section_id · feed_places,
 * 응답 sections[{placeId, content, photos}], 예전 photos 입력 호환, 카드 · 사진 · 본문 규칙
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedSectionIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private long me;

    @BeforeEach
    void setUp() {
        me = insertUser();
    }

    @Test
    @DisplayName("본문 나누기 켬: 카드 3개(사진 2장 · 사진 없음 · 장소 없음)가 순서대로 저장되고, 응답 sections · 게시물 본문 · 장소가 맞음")
    void createSplitSections() throws Exception {
        long cafe = insertPlace("카페");
        long restaurant = insertPlace("식당");
        long p0 = media(me);
        long p1 = media(me);
        long p2 = media(me);

        String body = create("""
                {"splitContent":true,"visibility":"PUBLIC","sections":[
                  {"placeId":"%s","content":"라떼 맛집","mediaFileIds":[%d,%d]},
                  {"placeId":"%s","content":"웨이팅 2시간"},
                  {"content":"집 가는 길","mediaFileIds":[%d]}]}
                """.formatted(publicIdOf(cafe), p0, p1, publicIdOf(restaurant), p2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        flush();

        assertThat((Boolean) JsonPath.read(body, "$.splitContent")).isTrue();
        assertThat((String) JsonPath.read(body, "$.content")).isEqualTo("라떼 맛집\n\n웨이팅 2시간\n\n집 가는 길");
        assertThat(JsonPath.<List<String>>read(body, "$.sections[*].placeId"))
                .containsExactly(publicIdOf(cafe), publicIdOf(restaurant), null);
        assertThat(JsonPath.<List<String>>read(body, "$.sections[*].content")).containsExactly("라떼 맛집", "웨이팅 2시간", "집 가는 길");
        assertThat(JsonPath.<List<Integer>>read(body, "$.sections[*].photos.length()")).containsExactly(2, 0, 1);
        // 예전 응답도 그대로: 사진 3장(카드 순서), 게시물 장소는 사진 없는 카드의 장소까지
        assertThat(JsonPath.<List<String>>read(body, "$.photos[*].placeId")).containsExactly(publicIdOf(cafe), publicIdOf(cafe), null);
        assertThat(JsonPath.<List<String>>read(body, "$.places[*].id")).containsExactlyInAnyOrder(publicIdOf(cafe), publicIdOf(restaurant));

        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(body, "$.id"));
        // DB: 카드 3개, 사진은 자기 카드를 가리키고 사진의 장소는 카드의 장소
        assertThat(jdbc.queryForList("SELECT sort_order FROM feed_sections WHERE feed_id = ? ORDER BY sort_order", Integer.class, feed))
                .containsExactly(0, 1, 2);
        List<Map<String, Object>> photos = jdbc.queryForList("""
                SELECT ph.media_file_id, s.sort_order AS card, ph.place_id, s.place_id AS card_place
                FROM feed_photos ph JOIN feed_sections s ON s.id = ph.section_id
                WHERE ph.feed_id = ? ORDER BY ph.sort_order
                """, feed);
        assertThat(photos).extracting(row -> ((Number) row.get("card")).intValue()).containsExactly(0, 0, 2);
        assertThat(photos).allSatisfy(row -> assertThat(row.get("place_id")).isEqualTo(row.get("card_place")));
    }

    @Test
    @DisplayName("사진 없이 글만: 장소 · 사진 없는 카드 하나, 응답 sections[0].photos는 빈 목록 (화면이 포스트잇으로 그림)")
    void textOnly() throws Exception {
        create("""
                {"content":"사진 없이 글만","visibility":"PUBLIC","sections":[{}]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.splitContent").value(false))
                .andExpect(jsonPath("$.content").value("사진 없이 글만"))
                .andExpect(jsonPath("$.sections.length()").value(1))
                .andExpect(jsonPath("$.sections[0].placeId").doesNotExist())
                .andExpect(jsonPath("$.sections[0].content").doesNotExist())
                .andExpect(jsonPath("$.sections[0].photos.length()").value(0))
                .andExpect(jsonPath("$.photos.length()").value(0));
    }

    @Test
    @DisplayName("예전 photos 입력도 받음: 앞 사진과 장소가 다르면 새 카드 (카페 · 카페 · 장소 없음 · 공원 → 카드 3개)")
    void legacyPhotosBecomeSections() throws Exception {
        long cafe = insertPlace("카페");
        long park = insertPlace("공원");
        String body = create("""
                {"content":"예전 입력","visibility":"PUBLIC","photos":[
                  {"mediaFileId":%d,"placeId":"%s"},{"mediaFileId":%d,"placeId":"%s"},
                  {"mediaFileId":%d,"placeId":null},{"mediaFileId":%d,"placeId":"%s"}]}
                """.formatted(media(me), publicIdOf(cafe), media(me), publicIdOf(cafe), media(me), media(me), publicIdOf(park)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$.sections[*].placeId")).containsExactly(publicIdOf(cafe), null, publicIdOf(park));
        assertThat(JsonPath.<List<Integer>>read(body, "$.sections[*].photos.length()")).containsExactly(2, 1, 1);
    }

    @Test
    @DisplayName("수정: 본문 나누기를 끄고 카드를 통째로 바꾸면 이전 카드 · 사진 연결은 남지 않음")
    void updateReplacesSections() throws Exception {
        long cafe = insertPlace("카페");
        String created = create("""
                {"splitContent":true,"visibility":"PUBLIC","sections":[{"placeId":"%s","content":"가","mediaFileIds":[%d]},{"content":"나"}]}
                """.formatted(publicIdOf(cafe), media(me)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");
        long photo = media(me);

        String updated = send(put("/api/v1/feeds/" + id), """
                {"content":"합친 글","visibility":"PUBLIC","sections":[{"mediaFileIds":[%d]}]}
                """.formatted(photo))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        flush();

        assertThat((Boolean) JsonPath.read(updated, "$.splitContent")).isFalse();
        assertThat((String) JsonPath.read(updated, "$.content")).isEqualTo("합친 글");
        assertThat(JsonPath.<List<Object>>read(updated, "$.sections")).hasSize(1);
        long feed = FeedTestIds.internalId(jdbc, id);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_sections WHERE feed_id = ?", Long.class, feed)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT media_file_id FROM feed_photos WHERE feed_id = ?", Long.class, feed)).containsExactly(photo);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_places WHERE feed_id = ?", Long.class, feed)).isZero();
    }

    @Test
    @DisplayName("본문 규칙: 나누기 켬 + 빈 카드 본문 400, 나누기 끔 + 카드 본문 400, 나누기 끔 + 게시물 본문 없음 400")
    void contentRules() throws Exception {
        create("""
                {"splitContent":true,"visibility":"PUBLIC","sections":[{"content":"글"},{"content":" "}]}
                """)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEED_SECTION_CONTENT_REQUIRED"));
        create("""
                {"content":"글","visibility":"PUBLIC","sections":[{"content":"카드 글"}]}
                """)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEED_SECTION_CONTENT_NOT_ALLOWED"));
        create("""
                {"content":"  ","visibility":"PUBLIC","sections":[{}]}
                """)
                .andExpect(status().isBadRequest());
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feeds WHERE user_id = ?", Long.class, me)).isZero();
    }

    @Test
    @DisplayName("상한: 카드 0개 · 11개 400, 사진은 카드에 나눠도 합쳐 11장이면 400 FEED_PHOTO_LIMIT_EXCEEDED")
    void limits() throws Exception {
        create("""
                {"content":"글","visibility":"PUBLIC","sections":[]}
                """).andExpect(status().isBadRequest());
        String eleven = IntStream.range(0, 11).mapToObj(i -> "{}").collect(Collectors.joining(","));
        create("{\"content\":\"글\",\"visibility\":\"PUBLIC\",\"sections\":[" + eleven + "]}").andExpect(status().isBadRequest());

        String six = IntStream.range(0, 6).mapToObj(i -> String.valueOf(media(me))).collect(Collectors.joining(","));
        String five = IntStream.range(0, 5).mapToObj(i -> String.valueOf(media(me))).collect(Collectors.joining(","));
        create("{\"content\":\"글\",\"visibility\":\"PUBLIC\",\"sections\":[{\"mediaFileIds\":[" + six + "]},{\"mediaFileIds\":[" + five + "]}]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEED_PHOTO_LIMIT_EXCEEDED"));
    }

    @Test
    @DisplayName("입력은 한 가지만: sections와 photos를 함께 보내면 400")
    void singleInput() throws Exception {
        create("""
                {"content":"글","visibility":"PUBLIC","sections":[{}],"photos":[]}
                """).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("카드 장소 연결은 사진 장소와 같은 규칙: 남의 비공개 장소면 404")
    void cardPlaceLinkRule() throws Exception {
        long other = insertUser();
        long othersPrivate = insertPlace("남의 비공개", "PRIVATE", other);

        create("""
                {"content":"글","visibility":"PUBLIC","sections":[{"placeId":"%s"}]}
                """.formatted(publicIdOf(othersPrivate))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("응답의 카드 장소: 내 비공개 장소는 나에게만 보이고 남에게는 null, 삭제된 장소는 모두에게 null (#314 리뷰)")
    void cardPlaceVisibility() throws Exception {
        long viewer = insertUser();
        long myPrivate = insertPlace("내 비공개", "PRIVATE", me);
        long willBeDeleted = insertPlace("지울 장소", "PUBLIC", null);
        long open = insertPlace("공개", "PUBLIC", null);
        String created = create("""
                {"content":"글","visibility":"PUBLIC","sections":[{"placeId":"%s"},{"placeId":"%s"},{"placeId":"%s"}]}
                """.formatted(publicIdOf(myPrivate), publicIdOf(willBeDeleted), publicIdOf(open)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");
        flush();
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", willBeDeleted);

        String mine = mvc.perform(as(me, get("/api/v1/feeds/" + id))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String others = mvc.perform(as(viewer, get("/api/v1/feeds/" + id))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(mine, "$.sections[*].placeId"))
                .containsExactly(publicIdOf(myPrivate), null, publicIdOf(open));
        assertThat(JsonPath.<List<String>>read(others, "$.sections[*].placeId"))
                .containsExactly(null, null, publicIdOf(open));
        // 카드 자체(순서 · 개수)는 그대로 남고 장소만 가려짐
        assertThat(JsonPath.<List<Object>>read(others, "$.sections")).hasSize(3);
    }

    @Test
    @DisplayName("사진 수는 사진 확인보다 먼저 봄: 없는 사진 id 11장이어도 사진 오류가 아니라 FEED_PHOTO_LIMIT_EXCEEDED (#314 리뷰)")
    void photoCountCheckedFirst() throws Exception {
        String six = IntStream.range(0, 6).mapToObj(i -> String.valueOf(900_000_000L + i)).collect(Collectors.joining(","));
        String five = IntStream.range(6, 11).mapToObj(i -> String.valueOf(900_000_000L + i)).collect(Collectors.joining(","));

        create("{\"content\":\"글\",\"visibility\":\"PUBLIC\",\"sections\":[{\"mediaFileIds\":[" + six + "]},{\"mediaFileIds\":[" + five + "]}]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEED_PHOTO_LIMIT_EXCEEDED"));
    }

    @Test
    @DisplayName("본문 나누기를 켜고 게시물 content도 보내면 말없이 버리지 않고 400 (#314 리뷰)")
    void splitRejectsPostContent() throws Exception {
        create("""
                {"splitContent":true,"content":"따로 쓴 본문","visibility":"PUBLIC","sections":[{"content":"카드 글"}]}
                """).andExpect(status().isBadRequest());
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feeds WHERE user_id = ?", Long.class, me)).isZero();
    }

    private ResultActions create(String json) throws Exception {
        return send(post("/api/v1/feeds"), json);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(as(me, request).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 INSERT · DELETE를 JDBC로 읽기 전에 내보냄
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private long insertPlace(String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility)
                VALUES (?, ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'SYSTEM', 'PUBLIC')
                RETURNING id
                """, Long.class, name);
    }

    // 공개 범위 · 주인을 정한 장소 (직접 등록한 장소처럼 CUSTOM)
    private long insertPlace(String name, String visibility, Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility, owner_id)
                VALUES (?, ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'CUSTOM', ?, ?)
                RETURNING id
                """, Long.class, name, visibility, ownerId);
    }

    private String publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, placeId);
    }

    private long media(long owner) {
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key) VALUES (?, 'UPLOADED', ?) RETURNING id",
                Long.class, owner, "feeds/" + UUID.randomUUID() + ".jpg");
    }

    private long insertUser() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
