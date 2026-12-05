package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import com.pickong.common.security.LoginUser;
import java.util.List;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * 컬렉션 검색 SQL (#368). 공개 범위 · 팔로우 · 차단(social) · 소유자(user) 테이블을 함께 읽으므로 실제 쿼리로 확인합니다.
 * 다른 테스트 데이터와 섞이지 않도록 제목에 테스트마다 다른 낱말을 씁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionSearchIntegrationTest {

    private static final String PREVIEW_PHOTO = "https://img.example/onyu-preview.jpg";
    private static final String LOCKED_PHOTO = "https://img.example/onyu-locked.jpg";
    private static final String LOCKED_ONLY_PHOTO = "https://img.example/onyu-locked-only.jpg";

    @Autowired
    CollectionSearchUseCase search;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
    }

    @Test
    @DisplayName("완전 일치, 앞부분 일치, 포함, 오타 순이고 같은 단계는 최신순")
    void rank() {
        collection(other, "온유카페투어", "PUBLIC", "2026-01-01T00:00:00Z");
        collection(other, "온유카페투어 성수", "PUBLIC", "2026-01-02T00:00:00Z");
        collection(other, "온유카페투어 망원", "PUBLIC", "2026-01-03T00:00:00Z");
        collection(other, "서울 온유카페투어", "PUBLIC", "2026-01-04T00:00:00Z");
        collection(other, "온유카페두어", "PUBLIC", "2026-01-05T00:00:00Z");
        collection(other, "전혀다른제목", "PUBLIC", "2026-01-06T00:00:00Z");

        assertThat(titles("온유카페투어")).containsExactly(
                "온유카페투어", "온유카페투어 망원", "온유카페투어 성수", "서울 온유카페투어", "온유카페두어");
    }

    @Test
    @DisplayName("오타 · 입력 도중 · 띄어쓰기 · 대소문자가 달라도 찾음")
    void typoPrefixSpacing() {
        collection(other, "온유 성수 카페 모음", "PUBLIC", null);
        collection(other, "Onyu Coffee List", "PUBLIC", null);

        assertThat(titles("온유 성수 카패")).containsExactly("온유 성수 카페 모음");
        assertThat(titles("온유 성")).containsExactly("온유 성수 카페 모음");
        assertThat(titles("온유성수카페")).containsExactly("온유 성수 카페 모음");
        assertThat(titles("onyu coffee")).containsExactly("Onyu Coffee List");
    }

    @Test
    @DisplayName("공개 범위: 전체 공개는 모두, 팔로워 공개는 팔로워 · 본인, 비공개는 본인만")
    void visibilityByRelation() {
        long followed = user();
        follow(me, followed);
        collection(other, "온유범위 남의공개", "PUBLIC", null);
        collection(other, "온유범위 남의팔로워", "FOLLOWERS", null);
        collection(other, "온유범위 남의비공개", "PRIVATE", null);
        collection(followed, "온유범위 팔로우한사람팔로워", "FOLLOWERS", null);
        collection(followed, "온유범위 팔로우한사람비공개", "PRIVATE", null);
        collection(me, "온유범위 내팔로워", "FOLLOWERS", null);
        collection(me, "온유범위 내비공개", "PRIVATE", null);

        assertThat(titles("온유범위")).containsExactlyInAnyOrder(
                "온유범위 남의공개", "온유범위 팔로우한사람팔로워", "온유범위 내팔로워", "온유범위 내비공개");
    }

    @Test
    @DisplayName("삭제 · 관리자 숨김 · 탐색 비노출(본인 것 포함) · 소유자가 ACTIVE가 아닌 컬렉션은 뺌")
    void excludesDeletedHiddenUnlistedInactive() {
        collection(other, "온유상태 정상", "PUBLIC", null);
        long deleted = collection(other, "온유상태 삭제", "PUBLIC", null);
        long hidden = collection(other, "온유상태 숨김", "PUBLIC", null);
        long unlisted = collection(other, "온유상태 비노출", "PUBLIC", null);
        long myUnlisted = collection(me, "온유상태 내비노출", "PRIVATE", null);
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted);
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden);
        jdbc.update("UPDATE collections SET is_listed = false WHERE id IN (?, ?)", unlisted, myUnlisted);
        String[][] inactive = {{"SUSPENDED", "정지"}, {"BANNED", "영구정지"}, {"WITHDRAWN_PENDING", "탈퇴중"}, {"WITHDRAWN", "탈퇴"}};
        for (String[] row : inactive) {
            long owner = user();
            collection(owner, "온유상태 " + row[1], "PUBLIC", null);
            jdbc.update("UPDATE users SET status = ? WHERE id = ?", row[0], owner);
        }

        assertThat(titles("온유상태")).containsExactly("온유상태 정상");
    }

    @Test
    @DisplayName("내가 차단한 사람 · 나를 차단한 사람의 컬렉션은 공개여도 빼고, 남끼리의 차단은 상관없음")
    void excludesBlocksBothWays() {
        long blockedByMe = user();
        long blockingMe = user();
        long stranger = user();
        block(me, blockedByMe);
        block(blockingMe, me);
        block(other, stranger);
        collection(blockedByMe, "온유차단 내가차단", "PUBLIC", null);
        collection(blockingMe, "온유차단 나를차단", "PUBLIC", null);
        collection(other, "온유차단 남끼리", "PUBLIC", null);

        assertThat(titles("온유차단")).containsExactly("온유차단 남끼리");
    }

    @Test
    @DisplayName("카드마다 소유자와 본인 여부를 채움")
    void ownerAndMine() {
        collection(me, "온유소유 내것", "PUBLIC", "2026-01-02T00:00:00Z");
        collection(other, "온유소유 남의것", "PUBLIC", "2026-01-01T00:00:00Z");

        List<CollectionSearchItem> found = search.search(me, "온유소유");

        assertThat(found).extracting(i -> i.collection().title(), i -> i.owner().id(), CollectionSearchItem::mine)
                .containsExactly(tuple("온유소유 내것", me, true), tuple("온유소유 남의것", other, false));
    }

    @Test
    @DisplayName("비로그인 검색은 401이고, 비소유자 카드에는 잠긴 장소와 그 표지가 없다")
    void paidCardHidesLockedPlaces() throws Exception {
        mvc.perform(get("/api/v1/search").servletPath("/api/v1").param("type", "collection").param("q", "온유잠금"))
                .andExpect(status().isUnauthorized());

        long withPreview = collection(other, "온유잠금 미리보기", "PUBLIC", "2026-02-01T00:00:00Z");
        long coverless = collection(other, "온유잠금 표지없음", "PUBLIC", "2026-02-02T00:00:00Z");
        jdbc.update("UPDATE collections SET price = 1900 WHERE id IN (?, ?)", withPreview, coverless);
        place(other, withPreview, 0, "온유미리보기없음", "미리보기주소1", 127.11, 37.51, null);
        place(other, withPreview, 1, "온유미리보기사진", "미리보기주소2", 127.12, 37.52, PREVIEW_PHOTO);
        String lockedId = place(other, withPreview, 2, "온유잠긴장소", "온유잠긴주소", 126.54321, 35.12345, LOCKED_PHOTO);
        place(other, coverless, 0, "온유빈미리보기1", "빈주소1", 127.21, 37.61, null);
        place(other, coverless, 1, "온유빈미리보기2", "빈주소2", 127.22, 37.62, null);
        place(other, coverless, 2, "온유잠긴표지", "온유잠긴표지주소", 126.4, 35.4, LOCKED_ONLY_PHOTO);

        String hidden = mvc.perform(get("/api/v1/search").servletPath("/api/v1")
                        .param("type", "collection").param("q", "온유잠금")
                        .with(authentication(member(me))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertPaidCards(hidden, PREVIEW_PHOTO);
        assertThat(hidden).doesNotContain(lockedId, LOCKED_PHOTO, LOCKED_ONLY_PHOTO, "온유잠긴", "126.54321", "35.12345");

        String owner = mvc.perform(get("/api/v1/search").servletPath("/api/v1")
                        .param("type", "collection").param("q", "온유잠금 표지없음")
                        .with(authentication(member(other))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(owner, "$.items[?(@.title == '온유잠금 표지없음')].coverImageUrl"))
                .containsExactly(LOCKED_ONLY_PHOTO);
    }

    @Test
    @DisplayName("POINT EMPTY는 SQL NULL이 아니고 좌표 함수는 NULL을 반환한다")
    void emptyGeographyHasNoCoordinates() {
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', 'empty-point', ST_GeogFromText('POINT EMPTY'), 'CAFE', 'PUBLIC')
                """);
        assertThat(jdbc.queryForObject("""
                SELECT location IS NOT NULL AND ST_X(location::geometry) IS NULL
                  FROM places WHERE name = 'empty-point'
                """, Boolean.class)).isTrue();
    }

    @Test
    @DisplayName("최대 50개")
    void limit() {
        for (int i = 0; i < 55; i++) {
            collection(other, "온유개수 " + i, "PUBLIC", null);
        }

        assertThat(titles("온유개수")).hasSize(CollectionSearchUseCase.MAX_RESULTS);
    }

    @Test
    @DisplayName("검색어의 % · _ · \\는 글자 그대로 찾음 (LIKE 이스케이프, #370)")
    void likeWildcardsAreLiteral() {
        collection(other, "온유할인 50% 모음", "PUBLIC", null);
        collection(other, "온유메뉴 a_b", "PUBLIC", null);
        collection(other, "온유경로 c\\d", "PUBLIC", null);
        collection(other, "온유보통 제목", "PUBLIC", null);

        // 한 글자라 오타 조건은 보지 않음: 이스케이프가 빠지면 %와 _는 모든 제목에 걸림
        assertThat(titles("%")).contains("온유할인 50% 모음").allMatch(title -> title.contains("%"));
        assertThat(titles("_")).contains("온유메뉴 a_b").allMatch(title -> title.contains("_"));
        assertThat(titles("\\")).contains("온유경로 c\\d").allMatch(title -> title.contains("\\"));
    }

    @Test
    @DisplayName("초성만 친 검색어는 제목 초성과 비교하고, 겹자음은 풀어서 찾음 (#410)")
    void choseong() {
        collection(other, "성수 카페", "PUBLIC", null);
        collection(other, "온유 밥상 모음", "PUBLIC", null);
        collection(other, "온유 저녁 산책", "PUBLIC", null);

        String choseong = jdbc.queryForObject(
                "SELECT title_choseong FROM collections WHERE title = '온유 밥상 모음' LIMIT 1", String.class);
        assertThat(choseong).isEqualTo(jdbc.queryForObject("SELECT collection_title_jamo('ㅇㅇㅂㅅㅁㅇ')", String.class));

        assertThat(titles("ㅅㅅㅋㅍ")).contains("성수 카페");
        // ㅂ + ㅅ을 이어 치면 입력기가 ㅄ 한 글자로 합침
        assertThat(titles("ㅇㅇㅄ")).contains("온유 밥상 모음").doesNotContain("온유 저녁 산책");
        assertThat(titles("ㅇㅇ ㅂㅅ")).contains("온유 밥상 모음");
    }

    @Test
    @DisplayName("입력 도중 받침이 붙은 검색어도 찾음 (성숰 → 성수 카페, #410)")
    void typingBatchim() {
        collection(other, "성수 카페", "PUBLIC", null);
        collection(other, "온유숲 산책", "PUBLIC", null);

        assertThat(titles("성숰")).contains("성수 카페");
        assertThat(titles("온윳")).contains("온유숲 산책");
    }

    @Test
    @DisplayName("같은 단계 안에서는 원래 검색어 일치가 받침을 옮긴 값으로만 일치한 것보다 먼저 (#410)")
    void originalQueryFirst() {
        // 둘 다 앞부분 일치(1단계): 온유수선 → 원래 검색어, 온유수서ㄴ → 받침을 옮긴 값. 최신순이면 수서나가 먼저지만 원래 검색어가 먼저
        collection(other, "온유수선집 지도", "PUBLIC", "2026-01-01T00:00:00Z");
        collection(other, "온유수서나 모음", "PUBLIC", "2026-02-01T00:00:00Z");

        assertThat(titles("온유수선")).containsSubsequence("온유수선집 지도", "온유수서나 모음");
    }

    @Test
    @DisplayName("초성 · 받침 옮긴 값으로 제목 전체가 같으면 완전 일치라, 더 오래돼도 앞부분 일치보다 먼저 (#429 리뷰)")
    void choseongExactMatchFirst() {
        collection(other, "온유 솔길", "PUBLIC", "2026-01-01T00:00:00Z");
        collection(other, "온유 솔길 모음", "PUBLIC", "2026-02-01T00:00:00Z");

        // 같은 단계였다면 최신순이라 모음이 먼저
        assertThat(titles("ㅇㅇㅅㄱ")).containsSubsequence("온유 솔길", "온유 솔길 모음");
    }

    @Test
    @DisplayName("초성 검색에도 공개 범위 · 차단 · 탐색 비노출 · 삭제 조건이 그대로 걸림 (#429 리뷰)")
    void choseongKeepsVisibilityRules() {
        long blocked = user();
        block(me, blocked);
        collection(other, "온유솔밭", "PUBLIC", null);
        collection(other, "온유솔밭 비공개", "PRIVATE", null);
        collection(blocked, "온유솔밭 차단", "PUBLIC", null);
        jdbc.update("UPDATE collections SET is_listed = false WHERE id = ?", collection(other, "온유솔밭 비노출", "PUBLIC", null));
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", collection(other, "온유솔밭 삭제", "PUBLIC", null));

        assertThat(titles("ㅇㅇㅅㅂ").stream().filter(title -> title.startsWith("온유솔밭"))).containsExactly("온유솔밭");
    }

    private List<String> titles(String query) {
        return search.search(me, query).stream().map(i -> i.collection().title()).toList();
    }

    private long user() {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long collection(long ownerId, String title, String visibility, String createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, ?, ?, COALESCE(?::timestamptz, now()), now()) RETURNING id
                """, Long.class, ownerId, title, visibility, createdAt);
    }

    private void follow(long follower, long followee) {
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", follower, followee);
    }

    private void block(long blocker, long blocked) {
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blocker, blocked);
    }

    private String place(long ownerId, long collectionId, int sortOrder, String name, String address,
            double longitude, double latitude, String imageUrl) {
        String publicId = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, address, location, category, visibility, image_url)
                VALUES ('SYSTEM', ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, 'CAFE', 'PUBLIC', ?)
                RETURNING public_id::text
                """, String.class, name, address, longitude, latitude, imageUrl);
        long placeId = jdbc.queryForObject("SELECT id FROM places WHERE public_id = ?::uuid", Long.class, publicId);
        long savedId = jdbc.queryForObject(
                "INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id",
                Long.class, ownerId, placeId);
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                VALUES (?, ?, ?, ?)
                """, collectionId, savedId, placeId, sortOrder);
        return publicId;
    }

    private static void assertPaidCards(String body, String previewPhoto) {
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].title"))
                .containsExactlyInAnyOrder("온유잠금 미리보기", "온유잠금 표지없음");
        assertThat(JsonPath.<List<Boolean>>read(body, "$.items[*].isLocked")).containsOnly(true);
        assertThat(JsonPath.<List<Integer>>read(body, "$.items[*].price")).containsOnly(1900);
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].saleStatus")).containsOnly("PAUSED");
        assertThat(JsonPath.<List<Boolean>>read(body, "$.items[*].isPurchased")).containsOnly(false);
        assertThat(JsonPath.<List<Integer>>read(body, "$.items[*].placeCount")).containsOnly(3);
        assertThat(JsonPath.<List<String>>read(body, "$.items[?(@.title == '온유잠금 미리보기')].coverImageUrl"))
                .containsExactly(previewPhoto);
        assertThat(JsonPath.<List<Object>>read(body, "$.items[?(@.title == '온유잠금 표지없음')].coverImageUrl"))
                .containsExactly(new Object[] {null});
        assertThat(body).doesNotContain("\"places\"", "\"address\"", "\"lat\"", "\"lng\"");
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
