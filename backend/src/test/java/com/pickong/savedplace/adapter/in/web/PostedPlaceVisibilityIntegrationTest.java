package com.pickong.savedplace.adapter.in.web;

import static com.pickong.savedplace.adapter.in.web.SavedPlacePhotoFixtures.member;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시물에 올린 내 장소의 공개 범위 (#312). 내 장소는 기본 비공개지만, 게시물에 올리면 그 게시물의 공개 범위
 * (PUBLIC · FOLLOWERS · PRIVATE, 차단 · 삭제 · 숨김 포함)를 따라 게시물 · 장소 상세 · 내 지도 저장 · 저장 목록에서 보입니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedPlacePhotoFixtures.FakeStorageConfig.class})
@Transactional
class PostedPlaceVisibilityIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private SavedPlacePhotoFixtures fx;
    private long author;
    private long viewer;
    private String placeId;
    private long placeDbId;

    @BeforeEach
    void setUp() throws Exception {
        fx = new SavedPlacePhotoFixtures(jdbc);
        author = fx.user();
        viewer = fx.user();
        // 작성자가 장소 직접 추가로 만든 내 장소 (비공개)
        String body = mvc.perform(as(author, post("/api/v1/places")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"노을 벤치\",\"lat\":37.5446,\"lng\":127.0525,\"category\":\"PARK\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        placeId = JsonPath.read(body, "$.id");
        placeDbId = jdbc.queryForObject("SELECT id FROM places WHERE public_id = ?::uuid", Long.class, placeId);
    }

    @Test
    @DisplayName("게시물에 올리기 전: 다른 회원은 상세 404, 저장 404")
    void notPostedYet() throws Exception {
        detail(viewer).andExpect(status().isNotFound());
        save(viewer).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("공개 게시물에 올리면: 다른 회원도 게시물에서 장소를 보고, 상세를 열고, 내 지도에 저장해 목록에서 본다 (복제본, #509)")
    void publicPost() throws Exception {
        long feed = postWithPlace("PUBLIC");

        mvc.perform(as(viewer, get("/api/v1/feeds/" + feedPublicId(feed))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[*].id").value(hasItem(placeId)));
        detail(viewer).andExpect(status().isOk()).andExpect(jsonPath("$.place.name").value("노을 벤치"));
        save(viewer).andExpect(status().isOk()).andExpect(jsonPath("$.createdPlaceIds[0]").value(placeId));
        mvc.perform(as(viewer, get("/api/v1/saved-places")))
                .andExpect(jsonPath("$[*].copiedFromPlaceId").value(hasItem(placeId)));
    }

    @Test
    @DisplayName("게시물 작성 흐름(지도에서 직접 지정 → 이 장소 연결 → 게시): 만든 장소는 작성자 내 지도에 있고, 게시물로 다른 회원에게 보인다")
    void composeFlow() throws Exception {
        long media = jdbc.queryForObject(
                "INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, 'u') RETURNING id",
                Long.class, author, "feeds/" + java.util.UUID.randomUUID() + ".jpg");
        String created = mvc.perform(as(author, post("/api/v1/feeds")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"노을\",\"visibility\":\"PUBLIC\",\"photos\":[{\"mediaFileId\":" + media
                                + ",\"placeId\":\"" + placeId + "\"}]}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String feedId = JsonPath.read(created, "$.id");
        // 게시물은 JPA로 저장되고 아래 조회는 SQL이라, 읽기 전에 내보냄
        entityManager.flush();
        entityManager.clear();

        mvc.perform(as(author, get("/api/v1/saved-places")))
                .andExpect(jsonPath("$[?(@.place.id == '" + placeId + "')].source.type").value(hasItem("CUSTOM")));
        mvc.perform(as(viewer, get("/api/v1/feeds/" + feedId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[*].placeId").value(hasItem(placeId)));
        detail(viewer).andExpect(status().isOk());
    }

    @Test
    @DisplayName("사진별 장소로만 올려도(feed_photos.place_id) 같은 기준으로 보인다")
    void photoPlaceOnly() throws Exception {
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, author);
        long media = jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url, purpose)
                VALUES (?, 'UPLOADED', ?, 'u', 'FEED') RETURNING id
                """, Long.class, author, "feeds/" + java.util.UUID.randomUUID() + ".webp");
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, place_id) VALUES (?, ?, 0, ?)", feed, media, placeDbId);

        detail(viewer).andExpect(status().isOk());
    }

    @Test
    @DisplayName("팔로워 공개 게시물: 팔로워만 보고, 팔로우하지 않은 회원은 404")
    void followersPost() throws Exception {
        postWithPlace("FOLLOWERS");

        detail(viewer).andExpect(status().isNotFound());
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", viewer, author);
        detail(viewer).andExpect(status().isOk());
    }

    @Test
    @DisplayName("나만 보기 게시물에 올려도 다른 회원은 404, 작성자는 그대로 본다")
    void privatePost() throws Exception {
        postWithPlace("PRIVATE");

        detail(viewer).andExpect(status().isNotFound());
        save(viewer).andExpect(status().isNotFound());
        detail(author).andExpect(status().isOk());
    }

    @Test
    @DisplayName("게시물이 지워지거나 숨겨지면 원본은 다시 안 보인다. 저장해 둔 회원은 복제본이라 목록에 그대로 남는다 (#509)")
    void followsPostLifecycle() throws Exception {
        long feed = postWithPlace("PUBLIC");
        save(viewer).andExpect(status().isOk());

        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE id = ?", feed);
        detail(viewer).andExpect(status().isNotFound());
        mvc.perform(as(viewer, get("/api/v1/saved-places")))
                .andExpect(jsonPath("$[*].place.id").value(not(hasItem(placeId))))
                .andExpect(jsonPath("$[*].copiedFromPlaceId").value(hasItem(placeId)));

        jdbc.update("UPDATE feeds SET hidden_at = NULL, deleted_at = now() WHERE id = ?", feed);
        detail(viewer).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("차단 사이면 공개 게시물에 올라가 있어도 404")
    void blocked() throws Exception {
        postWithPlace("PUBLIC");
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", author, viewer);

        detail(viewer).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("다른 회원의 지도 조회(GET /places)에는 게시물에 올렸어도 나오지 않음 (지도 표시 범위는 별도 기능)")
    void notOnPublicMap() throws Exception {
        postWithPlace("PUBLIC");

        mvc.perform(as(viewer, get("/api/v1/places"))
                        .param("bbox", "127.0,37.5,127.1,37.6").param("cluster", "false").param("system", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[*].id").value(not(hasItem(placeId))));
    }

    private long postWithPlace(String visibility) {
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', ?) RETURNING id",
                Long.class, author, visibility);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, placeDbId);
        return feed;
    }

    private String feedPublicId(long feed) {
        return jdbc.queryForObject("SELECT public_id::text FROM feeds WHERE id = ?", String.class, feed);
    }

    private ResultActions detail(long userId) throws Exception {
        return mvc.perform(as(userId, get("/api/v1/places/" + placeId)));
    }

    private ResultActions save(long userId) throws Exception {
        return mvc.perform(as(userId, post("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"" + placeId + "\"],\"collectionIds\":[]}"));
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1").with(csrf()).with(authentication(member(userId)));
    }
}
