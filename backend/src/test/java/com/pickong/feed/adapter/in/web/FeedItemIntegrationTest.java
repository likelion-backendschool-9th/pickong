package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * 게시물 항목(사진 · 텍스트, #308)을 실제 API와 DB(V49)로 확인함
 * 작성 · 응답 순서 · 본문 나누기 · 텍스트 장소 · 수정 · 삭제 · 입력 오류
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedItemIntegrationTest {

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
    @DisplayName("사진 · 텍스트 · 사진 순서로 올리면 응답 items가 그 순서, 같은 장소여도 묶지 않고 텍스트 장소도 게시물 장소에 들어감")
    void createKeepsItemOrder() throws Exception {
        long cafe = insertPlace("PUBLIC", null);
        long food = insertPlace("PUBLIC", null);
        long a = media(me);
        long b = media(me);

        String json = body(create(me, json("본문", true, List.of(
                photo(a, cafe, "라떼"), note(food, "웨이팅 2시간"), photo(b, cafe, "디저트")))).andExpect(status().isOk()));

        assertThat((List<String>) JsonPath.read(json, "$.items[*].type")).containsExactly("PHOTO", "NOTE", "PHOTO");
        assertThat((List<String>) JsonPath.read(json, "$.items[*].placeId"))
                .containsExactly(publicIdOf(cafe), publicIdOf(food), publicIdOf(cafe));
        assertThat((List<Object>) JsonPath.read(json, "$.items[*].caption")).containsExactly("라떼", null, "디저트");
        assertThat((String) JsonPath.read(json, "$.items[1].text")).isEqualTo("웨이팅 2시간");
        // 사진만 보는 예전 화면용 photos도 한마디를 실음
        assertThat((List<String>) JsonPath.read(json, "$.photos[*].caption")).containsExactly("라떼", "디저트");
        assertThat((Boolean) JsonPath.read(json, "$.splitContent")).isTrue();
        assertThat((List<String>) JsonPath.read(json, "$.places[*].id")).containsExactlyInAnyOrder(publicIdOf(cafe), publicIdOf(food));

        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(json, "$.id"));
        assertThat(jdbc.queryForList("SELECT sort_order FROM feed_photos WHERE feed_id = ? ORDER BY sort_order", Integer.class, feed))
                .containsExactly(0, 2);
        assertThat(jdbc.queryForObject("SELECT sort_order FROM feed_notes WHERE feed_id = ?", Integer.class, feed)).isEqualTo(1);
    }

    @Test
    @DisplayName("사진 id(mediaFileId)는 작성자 본인이 볼 때만 응답에 나옴, 다른 사람 · 비로그인은 null (#327)")
    void mediaFileIdOnlyForOwner() throws Exception {
        long photo = media(me);
        String json = body(create(me, json("본문", false, List.of(photo(photo, null, null), note(null, "메모")))).andExpect(status().isOk()));
        String id = JsonPath.read(json, "$.id");
        flush();

        String mine = body(mvc.perform(as(me, get("/api/v1/feeds/" + id))).andExpect(status().isOk()));
        assertThat(((Number) JsonPath.read(mine, "$.items[0].mediaFileId")).longValue()).isEqualTo(photo);
        assertThat(((Number) JsonPath.read(mine, "$.photos[0].mediaFileId")).longValue()).isEqualTo(photo);
        assertThat((Object) JsonPath.read(mine, "$.items[1].mediaFileId")).isNull();

        String others = body(mvc.perform(as(other, get("/api/v1/feeds/" + id))).andExpect(status().isOk()));
        assertThat((Object) JsonPath.read(others, "$.items[0].mediaFileId")).isNull();
        assertThat((Object) JsonPath.read(others, "$.photos[0].mediaFileId")).isNull();

        String anonymous = body(mvc.perform(get("/api/v1/feeds/" + id).servletPath("/api/v1")).andExpect(status().isOk()));
        assertThat((Object) JsonPath.read(anonymous, "$.items[0].mediaFileId")).isNull();
    }

    @Test
    @DisplayName("목록에 내 글 · 남의 글이 섞여도 사진 id는 내 글에만 나옴 (팔로잉 피드, #327 리뷰)")
    void mediaFileIdInMixedList() throws Exception {
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", me, other);
        long myPhoto = media(me);
        long othersPhoto = media(other);
        String mine = JsonPath.read(body(create(me, json("내 글", false, List.of(photo(myPhoto, null, null)))).andExpect(status().isOk())), "$.id");
        String others = JsonPath.read(body(create(other, json("남의 글", false, List.of(photo(othersPhoto, null, null)))).andExpect(status().isOk())), "$.id");
        flush();

        String list = body(mvc.perform(as(me, get("/api/v1/feeds").param("tab", "following").param("limit", "50"))).andExpect(status().isOk()));
        List<Number> myIds = JsonPath.read(list, "$.feeds[?(@.id == '" + mine + "')].items[0].mediaFileId");
        List<Object> othersIds = JsonPath.read(list, "$.feeds[?(@.id == '" + others + "')].items[0].mediaFileId");
        assertThat(myIds).hasSize(1);
        assertThat(myIds.getFirst().longValue()).isEqualTo(myPhoto);
        assertThat(othersIds).hasSize(1).containsOnlyNulls();
    }

    @Test
    @DisplayName("본문 나누기를 켜면 게시물 본문 없이 한마디만 써도 됨 (content null), 글이 하나도 없으면 400 FEED_TEXT_REQUIRED")
    void splitMakesContentOptional() throws Exception {
        String json = body(create(me, json(null, true, List.of(photo(media(me), null, "한마디")))).andExpect(status().isOk()));
        assertThat((Object) JsonPath.read(json, "$.content")).isNull();

        expectError(create(me, json(null, true, List.of(photo(media(me), null, null)))), 400, "FEED_TEXT_REQUIRED");
    }

    @Test
    @DisplayName("본문 나누기를 끄면 게시물 본문 필수(400 INVALID_INPUT), 한마디는 400 FEED_PHOTO_CAPTION_NOT_ALLOWED")
    void splitOffRules() throws Exception {
        expectError(create(me, json(" ", false, List.of(photo(media(me), null, null)))), 400, "INVALID_INPUT");
        expectError(create(me, json("본문", false, List.of(photo(media(me), null, "한마디")))), 400, "FEED_PHOTO_CAPTION_NOT_ALLOWED");
        assertNoFeedOf(me);
    }

    @Test
    @DisplayName("텍스트: 내용 필수(400), 본문 나누기를 꺼도 쓸 수 있음, 사진 10장 + 텍스트 10개까지 · 텍스트 11개면 400")
    void noteRules() throws Exception {
        expectError(create(me, json("본문", false, List.of(note(null, "  ")))), 400, "FEED_NOTE_CONTENT_REQUIRED");

        create(me, json("본문", false, List.of(note(null, "사진 없이 메모만")))).andExpect(status().isOk());

        List<String> full = IntStream.range(0, 20).mapToObj(i -> i % 2 == 0 ? photo(media(me), null, null) : note(null, "메모 " + i)).toList();
        create(me, json("본문", false, full)).andExpect(status().isOk());

        List<String> elevenNotes = IntStream.range(0, 11).mapToObj(i -> note(null, "메모 " + i)).toList();
        expectError(create(me, json("본문", false, elevenNotes)), 400, "FEED_NOTE_LIMIT_EXCEEDED");
    }

    @Test
    @DisplayName("텍스트 장소도 사진 장소와 같이 확인함: 남의 비공개 장소면 404 PLACE_NOT_FOUND, 게시물이 남지 않음")
    void notePlaceChecked() throws Exception {
        long othersPrivate = insertPlace("PRIVATE", other);

        expectError(create(me, json("본문", false, List.of(note(othersPrivate, "메모")))), 404, "PLACE_NOT_FOUND");
        assertNoFeedOf(me);
    }

    @Test
    @DisplayName("텍스트 장소는 사진 장소와 같이 게시물 공개 범위를 따름(#312): 내 비공개 장소를 붙인 공개 글을 다른 사람도 장소와 함께 봄")
    void notePlaceFollowsFeedVisibility() throws Exception {
        long mine = insertPlace("PRIVATE", me);
        String json = body(create(me, json("본문", false, List.of(note(mine, "내 장소 메모")))).andExpect(status().isOk()));
        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(json, "$.id"));
        flush();

        String viewed = body(mvc.perform(as(other, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)))).andExpect(status().isOk()));
        assertThat((String) JsonPath.read(viewed, "$.items[0].placeId")).isEqualTo(publicIdOf(mine));

        // 장소를 지우면 장소만 빠지고 텍스트는 그대로 보임
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", mine);
        String afterDelete = body(mvc.perform(as(other, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)))).andExpect(status().isOk()));
        assertThat((Object) JsonPath.read(afterDelete, "$.items[0].placeId")).isNull();
        assertThat((String) JsonPath.read(afterDelete, "$.items[0].text")).isEqualTo("내 장소 메모");
    }

    @Test
    @DisplayName("항목 모양 오류는 400 INVALID_INPUT: 사진인데 text, 텍스트인데 mediaFileId · caption, items와 photos를 함께 보냄")
    void shapeErrors() throws Exception {
        long photo = media(me);
        expectError(create(me, json("본문", true, List.of("{\"type\":\"PHOTO\",\"mediaFileId\":" + photo + ",\"text\":\"글\"}"))), 400, "INVALID_INPUT");
        expectError(create(me, json("본문", true, List.of("{\"type\":\"NOTE\",\"mediaFileId\":" + photo + ",\"text\":\"글\"}"))), 400, "INVALID_INPUT");
        expectError(create(me, json("본문", true, List.of("{\"type\":\"NOTE\",\"caption\":\"글\",\"text\":\"글\"}"))), 400, "INVALID_INPUT");
        String both = "{\"content\":\"본문\",\"visibility\":\"PUBLIC\",\"items\":[],\"photos\":[]}";
        expectError(create(me, both), 400, "INVALID_INPUT");
        assertNoFeedOf(me);
    }

    @Test
    @DisplayName("수정은 항목을 통째로 바꿈: 같은 자리 텍스트를 다시 넣어도 UNIQUE 충돌 없음, 삭제하면 텍스트도 사라짐")
    void updateAndDelete() throws Exception {
        long a = media(me);
        String created = body(create(me, json("본문", false, List.of(note(null, "처음 메모"), photo(a, null, null)))).andExpect(status().isOk()));
        long feed = FeedTestIds.internalId(jdbc, JsonPath.read(created, "$.id"));

        send(me, put("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)),
                json("본문", true, List.of(note(null, "바꾼 메모"), photo(a, null, "한마디")))).andExpect(status().isOk());
        flush();
        assertThat(jdbc.queryForObject("SELECT content FROM feed_notes WHERE feed_id = ?", String.class, feed)).isEqualTo("바꾼 메모");
        assertThat(jdbc.queryForObject("SELECT caption FROM feed_photos WHERE feed_id = ?", String.class, feed)).isEqualTo("한마디");

        String viewed = body(mvc.perform(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)))).andExpect(status().isOk()));
        assertThat((List<String>) JsonPath.read(viewed, "$.items[*].type")).containsExactly("NOTE", "PHOTO");

        mvc.perform(as(me, delete("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed)))).andExpect(status().isNoContent());
        flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_notes WHERE feed_id = ?", Long.class, feed)).isZero();
    }

    @Test
    @DisplayName("예전 형식(photos · mediaFileIds)도 사진 항목으로 받음: 본문 나누기 끔, 한마디 없음")
    void legacyInputs() throws Exception {
        String json = body(create(me, "{\"content\":\"본문\",\"visibility\":\"PUBLIC\",\"mediaFileIds\":[" + media(me) + "]}")
                .andExpect(status().isOk()));
        assertThat((List<String>) JsonPath.read(json, "$.items[*].type")).containsExactly("PHOTO");
        assertThat((Boolean) JsonPath.read(json, "$.splitContent")).isFalse();
    }

    private String photo(long mediaId, Long placeId, String caption) {
        return "{\"type\":\"PHOTO\",\"mediaFileId\":" + mediaId + ",\"placeId\":" + place(placeId)
                + ",\"caption\":" + quote(caption) + "}";
    }

    private String note(Long placeId, String text) {
        return "{\"type\":\"NOTE\",\"placeId\":" + place(placeId) + ",\"text\":" + quote(text) + "}";
    }

    private String place(Long placeId) {
        return placeId == null ? "null" : "\"" + publicIdOf(placeId) + "\"";
    }

    private static String quote(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static String json(String content, boolean split, List<String> items) {
        return "{\"content\":" + quote(content) + ",\"visibility\":\"PUBLIC\",\"splitContent\":" + split
                + ",\"items\":[" + items.stream().collect(Collectors.joining(",")) + "]}";
    }

    private ResultActions create(long userId, String json) throws Exception {
        return send(userId, post("/api/v1/feeds"), json);
    }

    private ResultActions send(long userId, MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(as(userId, request).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static void expectError(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    // 막힌 요청은 게시물도 항목도 남기지 않아야 됨
    private void assertNoFeedOf(long userId) {
        flush();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM feeds WHERE user_id = ?", Integer.class, userId)).isZero();
    }

    // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 INSERT · DELETE를 JDBC로 읽기 전에 내보냄
    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    private long insertPlace(String visibility, Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility, owner_id)
                VALUES ('장소', ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'CUSTOM', ?, ?)
                RETURNING id
                """, Long.class, visibility, ownerId);
    }

    private String publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, placeId);
    }

    private long media(long owner) {
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, ?) RETURNING id",
                Long.class, owner, "feeds/" + UUID.randomUUID() + ".jpg", "https://cdn.example/" + UUID.randomUUID() + ".jpg");
    }

    private long insertUser() {
        String username = "n" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
