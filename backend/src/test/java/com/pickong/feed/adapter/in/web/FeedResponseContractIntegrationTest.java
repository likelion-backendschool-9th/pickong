package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
 * 게시물 응답이 프론트 PostDto 모양으로 나가는지 실제 DB(users · media_files · places · 반응)로 확인함 (#206)
 * FeedViewQueryAdapter의 SQL 조건(사진 상태, 장소 공개 범위 · 삭제, 보는 사람 기준 반응)을 함께 검증함
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedResponseContractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long author;
    private String authorPublicId;
    private long viewer;

    @BeforeEach
    void setUp() {
        author = insertUser("작성자이름", "https://img.example/author.png", "서울");
        authorPublicId = jdbc.queryForObject("SELECT public_id::text FROM users WHERE id = ?", String.class, author);
        viewer = insertUser(null, null, null);
    }

    @Test
    @DisplayName("상세: 작성자는 공개 id · 아이디 · 표시 이름 · 프로필 사진 · 지역, 내부 userId는 없음")
    void author() throws Exception {
        long feed = insertFeed();

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        // 응답 id는 내부 숫자 id가 아니라 공개 id (#200)
        assertThat((String) JsonPath.read(body, "$.id")).isEqualTo(FeedTestIds.publicId(jdbc, feed));
        Map<String, Object> responseAuthor = JsonPath.read(body, "$.author");
        assertThat(responseAuthor)
                .containsEntry("id", authorPublicId)
                .containsEntry("nickname", "작성자이름")
                .containsEntry("profileImageUrl", "https://img.example/author.png")
                .containsEntry("region", "서울")
                .doesNotContainKey("email");
        assertThat(body).doesNotContain("\"userId\"");
    }

    @Test
    @DisplayName("이름이 없는 작성자의 표시 이름은 아이디")
    void nicknameFallsBackToUsername() throws Exception {
        long nameless = insertUser(null, null, null);
        long feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, nameless);
        String username = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, nameless);

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        assertThat((String) JsonPath.read(body, "$.author.nickname")).isEqualTo(username);
    }

    @Test
    @DisplayName("사진: 확인이 끝난 사진(UPLOADED, PROCESSED)만 sort_order 순서로, 업로드 중 · 실패 사진은 뺌")
    void photos() throws Exception {
        long feed = insertFeed();
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/second.jpg"), 1);
        insertPhoto(feed, insertMedia("PROCESSED", "https://cdn.example/first.jpg"), 0);
        insertPhoto(feed, insertMedia("PENDING", null), 2);
        insertPhoto(feed, insertMedia("FAILED", null), 3);

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        // 사진 주소는 저장된 파일 이름(storage_key)으로 만든 서명 주소 (#231). 순서는 sort_order
        List<String> paths = JsonPath.<List<String>>read(body, "$.photos[*].url").stream()
                .map(url -> java.net.URI.create(url).getPath()).toList();
        assertThat(paths).hasSize(2);
        assertThat(paths.get(0)).endsWith("-first.jpg");
        assertThat(paths.get(1)).endsWith("-second.jpg");
    }

    @Test
    @DisplayName("사진 주소: 저장된 공개 주소(url) 대신 1시간짜리 서명 주소, 같은 30분 안에 다시 불러도 같은 주소 (#231)")
    void photoUrlIsSigned() throws Exception {
        long feed = insertFeed();
        insertPhoto(feed, insertMedia("UPLOADED", "https://pub-old.example/signed.jpg"), 0);

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));
        String again = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        String url = JsonPath.read(body, "$.photos[0].url");
        assertThat(java.net.URI.create(url).getQuery()).contains("X-Amz-Expires=3600").contains("X-Amz-Signature=");
        assertThat(url).doesNotContain("pub-old.example");
        // 실제 시계를 써서 두 요청 사이에 정각 · 30분을 넘기면 서명 시각이 바뀌어 주소도 바뀜 (#275 리뷰)
        // 같은 30분 구간에서 서명했을 때(X-Amz-Date가 같을 때)만 주소가 같은지 비교함
        String second = JsonPath.read(again, "$.photos[0].url");
        if (signedAt(second).equals(signedAt(url))) {
            assertThat(second).isEqualTo(url);
        }
    }

    @Test
    @DisplayName("대표 사진: 첫 사진(sort_order)의 1시간 서명 주소로 302, 브라우저는 25분만 캐시(private), 비로그인도 전체 공개 글이면 열림")
    void coverRedirectsToFirstPhoto() throws Exception {
        long feed = insertFeed();
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/second.jpg"), 1);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/first.jpg"), 0);
        String cover = "/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/cover";

        for (MockHttpServletRequestBuilder request : List.of(as(viewer, get(cover)), api(get(cover)))) {
            String location = mvc.perform(request)
                    .andExpect(status().isFound())
                    .andExpect(header().string("Cache-Control", "max-age=1500, private"))
                    .andReturn().getResponse().getHeader("Location");
            assertThat(java.net.URI.create(location).getPath()).endsWith("-first.jpg");
            assertThat(java.net.URI.create(location).getQuery()).contains("X-Amz-Expires=3600").contains("X-Amz-Signature=");
        }
    }

    @Test
    @DisplayName("대표 사진: 볼 수 없는 글(팔로워 공개를 팔로우하지 않은 사람)은 상세와 같이 막히고, 사진이 없으면 404 FEED_PHOTO_NOT_FOUND")
    void coverFollowsReadableRules() throws Exception {
        long followersOnly = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'FOLLOWERS') RETURNING id", Long.class, author);
        insertPhoto(followersOnly, insertMedia("UPLOADED", "https://cdn.example/secret.jpg"), 0);
        String hidden = "/api/v1/feeds/" + FeedTestIds.publicId(jdbc, followersOnly);
        int detailStatus = mvc.perform(as(viewer, get(hidden))).andReturn().getResponse().getStatus();
        assertThat(detailStatus).isGreaterThanOrEqualTo(400);
        mvc.perform(as(viewer, get(hidden + "/cover")))
                .andExpect(status().is(detailStatus))
                .andExpect(header().doesNotExist("Location"));

        long noPhoto = insertFeed();
        mvc.perform(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, noPhoto) + "/cover")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FEED_PHOTO_NOT_FOUND"));
    }

    // 서명 주소의 서명 시각 (X-Amz-Date 값)
    private static String signedAt(String url) {
        return java.util.Arrays.stream(java.net.URI.create(url).getQuery().split("&"))
                .filter(param -> param.startsWith("X-Amz-Date="))
                .findFirst().orElseThrow();
    }

    @Test
    @DisplayName("장소: 삭제된 장소와 남의 비공개 장소는 게시물 장소 · 사진 장소 모두에서 빠지고, 장소 주인에게는 보임")
    void places() throws Exception {
        long feed = insertFeed();
        long publicPlace = insertPlace("공개 카페", "PUBLIC", null, false);
        long deletedPlace = insertPlace("삭제된 곳", "PUBLIC", null, true);
        long othersPrivate = insertPlace("남의 비공개", "PRIVATE", author, false);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/p0.jpg"), 0, publicPlace);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/p1.jpg"), 1, deletedPlace);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/p2.jpg"), 2, othersPrivate);
        for (long place : List.of(publicPlace, deletedPlace, othersPrivate)) {
            jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feed, place);
        }
        String publicPlaceId = publicIdOf(publicPlace);

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        List<String> names = JsonPath.read(body, "$.places[*].name");
        assertThat(names).containsExactly("공개 카페");
        assertThat((String) JsonPath.read(body, "$.places[0].id")).isEqualTo(publicPlaceId);
        // 사진 장소도 같은 기준: 볼 수 없는 장소를 붙인 사진은 placeId가 null
        assertThat(JsonPath.<List<String>>read(body, "$.photos[*].placeId")).containsExactly(publicPlaceId, null, null);

        // 비공개 장소의 주인이 보면 그 장소도 보임
        String ownerBody = getBody(as(author, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));
        assertThat(JsonPath.<List<String>>read(ownerBody, "$.places[*].name")).containsExactlyInAnyOrder("공개 카페", "남의 비공개");
        assertThat(JsonPath.<List<String>>read(ownerBody, "$.photos[*].placeId"))
                .containsExactly(publicPlaceId, null, publicIdOf(othersPrivate));
    }

    @Test
    @DisplayName("사진별 장소: 장소가 여러 개여도 사진마다 붙인 장소가 그대로, 장소를 안 붙인 사진은 null (#214)")
    void photoPlacesPerPhoto() throws Exception {
        long feed = insertFeed();
        long a = insertPlace("A", "PUBLIC", null, false);
        long b = insertPlace("B", "PUBLIC", null, false);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/a.jpg"), 0, a);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/none.jpg"), 1, null);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/b.jpg"), 2, b);
        insertPhoto(feed, insertMedia("UPLOADED", "https://cdn.example/a2.jpg"), 3, a);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?), (?, ?)", feed, a, feed, b);

        String body = getBody(as(viewer, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed))));

        assertThat((List<?>) JsonPath.read(body, "$.places")).hasSize(2);
        assertThat(JsonPath.<List<String>>read(body, "$.photos[*].placeId"))
                .containsExactly(publicIdOf(a), null, publicIdOf(b), publicIdOf(a));
    }

    @Test
    @DisplayName("좋아요 · 북마크 여부는 보는 사람 기준, 목록에서도 게시물마다 맞게 붙고 비로그인은 false")
    void reactionsPerViewerAndPerFeed() throws Exception {
        long liked = insertFeed();
        long bookmarked = insertFeed();
        jdbc.update("INSERT INTO feed_likes (feed_id, user_id) VALUES (?, ?)", liked, viewer);
        jdbc.update("INSERT INTO feed_bookmarks (feed_id, user_id) VALUES (?, ?)", bookmarked, viewer);
        // 다른 사람의 반응은 보는 사람 값에 섞이지 않아야 됨
        jdbc.update("INSERT INTO feed_bookmarks (feed_id, user_id) VALUES (?, ?)", liked, author);

        String page = getBody(as(viewer, get("/api/v1/users/" + usernameOf(author) + "/feeds").param("limit", "10")));
        assertThat(flag(page, liked, "isLiked")).isTrue();
        assertThat(flag(page, liked, "isBookmarked")).isFalse();
        assertThat(flag(page, bookmarked, "isLiked")).isFalse();
        assertThat(flag(page, bookmarked, "isBookmarked")).isTrue();

        String anonymous = getBody(api(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, liked))));
        assertThat((Boolean) JsonPath.read(anonymous, "$.isLiked")).isFalse();
        assertThat((Boolean) JsonPath.read(anonymous, "$.isBookmarked")).isFalse();
    }

    private boolean flag(String pageBody, long feedId, String field) {
        List<Boolean> values = JsonPath.read(pageBody, "$.feeds[?(@.id == '" + FeedTestIds.publicId(jdbc, feedId) + "')]." + field);
        assertThat(values).hasSize(1);
        return values.get(0);
    }

    private String getBody(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private long insertFeed() {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, author);
    }

    // url은 공개 버킷 시절 저장되던 공개 주소. 파일 이름은 그 주소의 마지막 부분을 붙여 응답에서 어떤 사진인지 알 수 있게 함
    private long insertMedia(String status, String url) {
        String name = url == null ? status.toLowerCase() + ".jpg" : url.substring(url.lastIndexOf('/') + 1);
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, author, status, "feeds/" + UUID.randomUUID() + "-" + name, url);
    }

    private void insertPhoto(long feedId, long mediaId, int sortOrder) {
        insertPhoto(feedId, mediaId, sortOrder, null);
    }

    private void insertPhoto(long feedId, long mediaId, int sortOrder, Long placeId) {
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, place_id) VALUES (?, ?, ?, ?)",
                feedId, mediaId, sortOrder, placeId);
    }

    private String publicIdOf(long placeId) {
        return jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, placeId);
    }

    private long insertPlace(String name, String visibility, Long ownerId, boolean deleted) {
        return jdbc.queryForObject("""
                INSERT INTO places (name, location, source_type, visibility, owner_id, deleted_at)
                VALUES (?, ST_SetSRID(ST_MakePoint(126.97, 37.56), 4326)::geography, 'CUSTOM', ?, ?, CASE WHEN ? THEN now() END)
                RETURNING id
                """, Long.class, name, visibility, ownerId, deleted);
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }

    private long insertUser(String displayName, String profileImageUrl, String region) {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("""
                INSERT INTO users (username, email, display_name, profile_image_url, region) VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Long.class, username, username + "@example.com", displayName, profileImageUrl, region);
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf());
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return api(request).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
