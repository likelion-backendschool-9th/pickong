package com.pickong.savedplace.adapter.in.web;

import static com.pickong.savedplace.adapter.in.web.SavedPlacePhotoFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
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
import com.pickong.media.domain.vo.MediaPurpose;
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
 * POST /places 내 장소 만들기 (#312)를 실제 보안 필터 · SQL · 제약으로 확인합니다.
 * 장소 생성과 내 지도 저장이 함께 되는지, 항상 비공개인지, 다른 회원에게 보이지 않는지가 핵심입니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedPlacePhotoFixtures.FakeStorageConfig.class})
@Transactional
class MyPlaceIntegrationTest {

    private static final String VALID = """
            {"name":"노을 벤치","lat":37.5446,"lng":127.0525,"category":"CAFE","description":"산책길 끝"}
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private SavedPlacePhotoFixtures fx;
    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        fx = new SavedPlacePhotoFixtures(jdbc);
        me = fx.user();
        other = fx.user();
    }

    @Test
    @DisplayName("201: CUSTOM · 비공개 · 내가 만든 장소가 생기고, 같은 요청에서 내 지도에 저장된다 (응답: PlaceDto + savedPlaceId)")
    void createsAndSaves() throws Exception {
        String body = create(me, VALID)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.name").value("노을 벤치"))
                .andExpect(jsonPath("$.category").value("CAFE"))
                .andExpect(jsonPath("$.description").value("산책길 끝"))
                .andExpect(jsonPath("$.lat").value(37.5446))
                .andExpect(jsonPath("$.lng").value(127.0525))
                .andExpect(jsonPath("$.isCustom").value(true))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.savedPlaceId").isString())
                // PlaceDto 필드는 한 단계 위로 펼쳐져 있고 place 객체는 따로 없음 (@JsonUnwrapped)
                .andExpect(jsonPath("$.place").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String placeId = JsonPath.read(body, "$.id");
        String savedPlaceId = JsonPath.read(body, "$.savedPlaceId");

        Map<String, Object> place = jdbc.queryForMap(
                "SELECT id, source_type, visibility, owner_id, image_url FROM places WHERE public_id = ?::uuid", placeId);
        assertThat(place).containsEntry("source_type", "CUSTOM").containsEntry("visibility", "PRIVATE")
                .containsEntry("owner_id", me).containsEntry("image_url", null);
        Map<String, Object> saved = jdbc.queryForMap("SELECT user_id, place_id, source_type FROM saved_places WHERE id = ?",
                Long.parseLong(savedPlaceId));
        assertThat(saved).containsEntry("user_id", me).containsEntry("place_id", place.get("id"))
                .containsEntry("source_type", "CUSTOM");
    }

    @Test
    @DisplayName("공개 범위 · 사진 주소를 보내도 무시하고 항상 비공개 · 사진 없음 (내 장소의 공개 구분은 쓰지 않음)")
    void ignoresVisibilityAndImageUrl() throws Exception {
        create(me, """
                {"name":"벤치","lat":37.5,"lng":127.0,"category":"CAFE","visibility":"PUBLIC","imageUrl":"blob:http://x/1"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.imageUrl").isEmpty());

        assertThat(fx.count("SELECT count(*) FROM places WHERE owner_id = ? AND visibility = 'PUBLIC'", me)).isZero();
    }

    @Test
    @DisplayName("만든 장소는 내 지도 목록에 출처 '직접 등록'으로 나온다")
    void appearsInMyList() throws Exception {
        String placeId = JsonPath.read(create(me, VALID).andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(asMember(me, get("/api/v1/saved-places")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].place.id").value(placeId))
                .andExpect(jsonPath("$[0].place.isCustom").value(true))
                .andExpect(jsonPath("$[0].source.type").value("CUSTOM"))
                .andExpect(jsonPath("$[0].photo").isEmpty());
    }

    @Test
    @DisplayName("상세: 만든 사람은 비공개 장소를 열 수 있고(saved 포함), 다른 회원은 404")
    void detailOnlyForOwner() throws Exception {
        String placeId = JsonPath.read(create(me, VALID).andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(asMember(me, get("/api/v1/places/" + placeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.place.isCustom").value(true))
                .andExpect(jsonPath("$.saved.source.type").value("CUSTOM"));
        mvc.perform(asMember(other, get("/api/v1/places/" + placeId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("지도 조회: 다른 회원의 지도(SYSTEM이 아닌 장소)에는 내가 만든 장소가 나오지 않음")
    void notOnOthersMap() throws Exception {
        String placeId = JsonPath.read(create(me, VALID).andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(asMember(other, get("/api/v1/places"))
                        .param("bbox", "127.0,37.5,127.1,37.6").param("cluster", "false").param("system", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[*].id").value(not(hasItem(placeId))));
    }

    @Test
    @DisplayName("만든 장소에 저장 장소 사진(#301)을 바로 붙일 수 있음 (장소 직접 추가의 사진 단계)")
    void photoCanBeAttached() throws Exception {
        String savedPlaceId = JsonPath.read(create(me, VALID).andReturn().getResponse().getContentAsString(), "$.savedPlaceId");
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);

        mvc.perform(asMember(me, post("/api/v1/saved-places/" + savedPlaceId + "/photos"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":" + media + "}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(post("/api/v1/places").servletPath("/api/v1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("입력 오류는 400이고 장소 · 저장 장소를 하나도 만들지 않음")
    void invalidInput() throws Exception {
        String[][] cases = {
                {"{\"lat\":37.5,\"lng\":127.0,\"category\":\"CAFE\"}", "SUBMISSION_NAME_REQUIRED"},
                {"{\"name\":\"" + "가".repeat(41) + "\",\"lat\":37.5,\"lng\":127.0,\"category\":\"CAFE\"}", "NAME_TOO_LONG"},
                {"{\"name\":\"벤치\",\"lat\":37.5,\"lng\":127.0}", "CATEGORY_REQUIRED"},
                {"{\"name\":\"벤치\",\"lat\":37.5,\"lng\":127.0,\"category\":\"NOPE\"}", "INVALID_CATEGORY"},
                {"{\"name\":\"벤치\",\"lat\":37.5,\"lng\":127.0,\"category\":\"CAFE\",\"description\":\"" + "가".repeat(201) + "\"}",
                        "DESCRIPTION_TOO_LONG"},
                {"{\"name\":\"벤치\",\"lng\":127.0,\"category\":\"CAFE\"}", "INVALID_COORDINATES"},
                {"{\"name\":\"벤치\",\"lat\":91,\"lng\":127.0,\"category\":\"CAFE\"}", "INVALID_COORDINATES"},
        };
        for (String[] c : cases) {
            create(me, c[0]).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(c[1]));
        }

        assertThat(fx.count("SELECT count(*) FROM places WHERE owner_id = ?", me)).isZero();
        assertThat(fx.count("SELECT count(*) FROM saved_places WHERE user_id = ?", me)).isZero();
    }

    private ResultActions create(long userId, String json) throws Exception {
        return mvc.perform(asMember(userId, post("/api/v1/places")).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static MockHttpServletRequestBuilder asMember(long userId, MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1").with(csrf()).with(authentication(member(userId)));
    }
}
