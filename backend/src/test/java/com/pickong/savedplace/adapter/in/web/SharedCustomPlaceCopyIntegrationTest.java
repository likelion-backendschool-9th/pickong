package com.pickong.savedplace.adapter.in.web;

import static com.pickong.savedplace.adapter.in.web.SavedPlacePhotoFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import java.util.List;
import java.util.Map;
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
 * 남이 공유한 내 장소를 가져오면 내 소유의 복제본으로 저장 (#509). 실제 PostgreSQL에서 저장 API → 저장 목록 · 장소 상세까지 확인합니다.
 * SYSTEM 장소와 내가 만든 장소는 복제하지 않고 원래 장소를 그대로 저장합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedPlacePhotoFixtures.FakeStorageConfig.class})
@Transactional
class SharedCustomPlaceCopyIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private SavedPlacePhotoFixtures fx;
    private long author;
    private long viewer;
    private String placeId;
    private long placeDbId;
    private long feed;
    private String feedPublicId;

    @BeforeEach
    void setUp() throws Exception {
        fx = new SavedPlacePhotoFixtures(jdbc);
        author = fx.user();
        viewer = fx.user();
        // 작성자의 내 장소(비공개)를 공개 게시물에 올림
        String body = mvc.perform(as(author, post("/api/v1/places")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"노을 벤치\",\"lat\":37.5446,\"lng\":127.0525,\"category\":\"PARK\","
                                + "\"description\":\"산책길 끝\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        placeId = JsonPath.read(body, "$.id");
        placeDbId = jdbc.queryForObject("SELECT id FROM places WHERE public_id = ?::uuid", Long.class, placeId);
        feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, author);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, placeDbId);
        feedPublicId = jdbc.queryForObject("SELECT public_id::text FROM feeds WHERE id = ?", String.class, feed);
    }

    @Test
    @DisplayName("게시물에서 저장하면 같은 이름 · 위치 · 카테고리 · 설명의 내 비공개 장소를 만들어 저장하고, 출처 게시물을 남긴다")
    void savesOwnCopy() throws Exception {
        saveFromFeed(viewer).andExpect(status().isOk()).andExpect(jsonPath("$.createdPlaceIds[0]").value(placeId));

        Map<String, Object> copy = copyOf(viewer);
        assertThat(copy).containsEntry("source_type", "CUSTOM").containsEntry("visibility", "PRIVATE")
                .containsEntry("name", "노을 벤치").containsEntry("category", "PARK").containsEntry("description", "산책길 끝");
        assertThat(jdbc.queryForObject("""
                SELECT ST_Equals(c.location::geometry, o.location::geometry)
                  FROM places c JOIN places o ON o.id = c.copied_from_place_id WHERE c.id = ?
                """, Boolean.class, copy.get("id"))).isTrue();
        String copyId = copy.get("public_id").toString();

        mvc.perform(as(viewer, get("/api/v1/saved-places")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].place.id").value(copyId))
                .andExpect(jsonPath("$[0].place.isCustom").value(true))
                .andExpect(jsonPath("$[0].place.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$[0].copiedFromPlaceId").value(placeId))
                .andExpect(jsonPath("$[0].source.type").value("POST"))
                .andExpect(jsonPath("$[0].source.refId").value(feedPublicId));
        // 원본은 그대로 작성자 것
        assertThat(jdbc.queryForObject("SELECT owner_id FROM places WHERE id = ?", Long.class, placeDbId)).isEqualTo(author);
    }

    @Test
    @DisplayName("같은 장소를 다시 저장하면 새로 만들지 않고 기존 복제본에 연결한다(linked)")
    void reusesCopy() throws Exception {
        saveFromFeed(viewer).andExpect(status().isOk());

        saveFromFeed(viewer).andExpect(status().isOk())
                .andExpect(jsonPath("$.createdPlaceIds.length()").value(0))
                .andExpect(jsonPath("$.linkedPlaceIds[0]").value(placeId));

        assertThat(fx.count("SELECT count(*) FROM places WHERE owner_id = ? AND copied_from_place_id = ?", viewer, placeDbId)).isOne();
        assertThat(fx.count("SELECT count(*) FROM saved_places WHERE user_id = ?", viewer)).isOne();
    }

    @Test
    @DisplayName("저장을 지웠다가 다시 가져와도 남아 있는 같은 복제본을 다시 쓴다")
    void reusesCopyAfterUnsave() throws Exception {
        saveFromFeed(viewer).andExpect(status().isOk());
        long copy = (long) copyOf(viewer).get("id");
        long savedId = jdbc.queryForObject("SELECT id FROM saved_places WHERE user_id = ?", Long.class, viewer);
        mvc.perform(as(viewer, delete("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + savedId + "\"]}"))
                .andExpect(status().is2xxSuccessful());

        saveFromFeed(viewer).andExpect(status().isOk()).andExpect(jsonPath("$.createdPlaceIds[0]").value(placeId));

        assertThat(jdbc.queryForObject("SELECT place_id FROM saved_places WHERE user_id = ?", Long.class, viewer)).isEqualTo(copy);
    }

    @Test
    @DisplayName("원래 게시물이 지워지거나 비공개가 되거나, 차단하거나, 원본 장소가 지워져도 가져온 장소는 목록 · 상세에 남는다")
    void copySurvivesSourceChanges() throws Exception {
        saveFromFeed(viewer).andExpect(status().isOk());
        String copyId = copyOf(viewer).get("public_id").toString();

        jdbc.update("UPDATE feeds SET visibility = 'PRIVATE' WHERE id = ?", feed);
        jdbc.update("UPDATE feeds SET deleted_at = now() WHERE id = ?", feed);
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", author, viewer);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", placeDbId);

        mvc.perform(as(viewer, get("/api/v1/saved-places")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].place.id").value(copyId))
                .andExpect(jsonPath("$[0].source.refId").doesNotExist());
        mvc.perform(as(viewer, get("/api/v1/places/" + copyId))).andExpect(status().isOk())
                .andExpect(jsonPath("$.place.name").value("노을 벤치"));
        mvc.perform(as(viewer, get("/api/v1/places/" + placeId))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("원래 게시물에서 원본 장소 상세를 열어도 내 저장 기록(복제본)이 보인다")
    void originalDetailShowsMySavedCopy() throws Exception {
        saveFromFeed(viewer).andExpect(status().isOk());
        String savedId = jdbc.queryForObject("SELECT id::text FROM saved_places WHERE user_id = ?", String.class, viewer);

        mvc.perform(as(viewer, get("/api/v1/places/" + placeId))).andExpect(status().isOk())
                .andExpect(jsonPath("$.place.id").value(placeId))
                .andExpect(jsonPath("$.saved.id").value(savedId))
                .andExpect(jsonPath("$.saved.copiedFromPlaceId").value(placeId));
    }

    @Test
    @DisplayName("다른 회원이 각자 가져오면 각자의 복제본이 생긴다")
    void copiesPerMember() throws Exception {
        long other = fx.user();

        saveFromFeed(viewer).andExpect(status().isOk());
        saveFromFeed(other).andExpect(status().isOk());

        assertThat(copyOf(viewer).get("id")).isNotEqualTo(copyOf(other).get("id"));
        assertThat(fx.count("SELECT count(*) FROM places WHERE copied_from_place_id = ?", placeDbId)).isEqualTo(2);
    }

    @Test
    @DisplayName("SYSTEM 장소와 내가 만든 장소는 복제하지 않고 원래 장소를 저장한다")
    void noCopyForSystemOrOwnPlace() throws Exception {
        long system = fx.systemPlace("시스템 카페");
        String systemId = fx.placePublicId(system).toString();
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, system);

        save(viewer, List.of(systemId)).andExpect(status().isOk());
        // 작성자는 자기 장소를 이미 저장해 둠(직접 등록) → 다시 저장해도 복제하지 않고 연결
        save(author, List.of(placeId)).andExpect(status().isOk()).andExpect(jsonPath("$.linkedPlaceIds[0]").value(placeId));

        assertThat(jdbc.queryForObject("SELECT place_id FROM saved_places WHERE user_id = ?", Long.class, viewer)).isEqualTo(system);
        assertThat(fx.count("SELECT count(*) FROM places WHERE copied_from_place_id IS NOT NULL AND copied_from_place_id IN (?, ?)",
                system, placeDbId)).isZero();
    }

    @Test
    @DisplayName("볼 수 없는 남의 장소(게시물 비공개)는 지금처럼 404이고 복제본도 만들지 않는다")
    void invisibleNotCopied() throws Exception {
        jdbc.update("UPDATE feeds SET visibility = 'PRIVATE' WHERE id = ?", feed);

        saveFromFeed(viewer).andExpect(status().isNotFound());

        assertThat(fx.count("SELECT count(*) FROM places WHERE copied_from_place_id = ?", placeDbId)).isZero();
    }

    private Map<String, Object> copyOf(long userId) {
        return jdbc.queryForMap("""
                SELECT id, public_id, source_type, visibility, name, category, description
                  FROM places WHERE owner_id = ? AND copied_from_place_id = ?
                """, userId, placeDbId);
    }

    private ResultActions saveFromFeed(long userId) throws Exception {
        return mvc.perform(as(userId, post("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"" + placeId + "\"],\"collectionIds\":[],"
                        + "\"source\":{\"type\":\"POST\",\"refId\":\"" + feedPublicId + "\",\"label\":\"게시물\"}}"));
    }

    private ResultActions save(long userId, List<String> placeIds) throws Exception {
        String ids = String.join("\",\"", placeIds);
        return mvc.perform(as(userId, post("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeIds\":[\"" + ids + "\"],\"collectionIds\":[]}"));
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1").with(csrf()).with(authentication(member(userId)));
    }
}
