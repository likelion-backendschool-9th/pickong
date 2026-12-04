package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 컬렉션 검색 SQL (#368). 공개 범위 · 팔로우 · 차단(social) · 소유자(user) 테이블을 함께 읽으므로 실제 쿼리로 확인합니다.
 * 다른 테스트 데이터와 섞이지 않도록 제목에 테스트마다 다른 낱말을 씁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionSearchIntegrationTest {

    @Autowired
    CollectionSearchUseCase search;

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

    private List<String> titles(String query) {
        return search.search(me, query).stream().map(i -> i.collection().title()).toList();
    }

    private long user() {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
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
}
