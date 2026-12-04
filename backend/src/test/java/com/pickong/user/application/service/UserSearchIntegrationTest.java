package com.pickong.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.port.in.UserSearchUseCase;
import java.util.List;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 검색 SQL (#367). 차단 · 팔로우(social 모듈 테이블)를 읽는 조회 SQL이라 실제 쿼리로 확인합니다.
 * 다른 테스트 데이터와 섞이지 않도록 테스트마다 아이디 앞에 임의 접두어를 붙입니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class UserSearchIntegrationTest {

    @Autowired
    UserSearchUseCase search;

    @Autowired
    JdbcTemplate jdbc;

    /** 영문 소문자 5글자. 아이디는 20자까지라 접두어 + 최대 15자 */
    private String p;
    private long viewer;

    @BeforeEach
    void setUp() {
        p = randomLetters(5);
        viewer = user(p + "viewer");
    }

    @Test
    @DisplayName("완전 일치, 앞부분 일치, 포함 순이고 같으면 아이디 오름차순")
    void rank() {
        user(p + "kim");
        user(p + "kimpick");
        user(p + "kim_ab");
        user("a" + p + "kim");
        user("b" + p + "kim");

        assertThat(names(p + "kim"))
                .containsExactly(p + "kim", p + "kim_ab", p + "kimpick", "a" + p + "kim", "b" + p + "kim");
    }

    @Test
    @DisplayName("대소문자를 무시하고, 맨 앞의 @ 하나와 앞뒤 공백을 떼고 찾음")
    void caseAndAt() {
        user(p + "kim");

        assertThat(names("  @" + p.toUpperCase() + "KIM ")).containsExactly(p + "kim");
    }

    @Test
    @DisplayName("밑줄은 와일드카드가 아니라 글자로 비교함")
    void underscoreIsLiteral() {
        user(p + "a_b");
        user(p + "axb");

        assertThat(names(p + "a_b")).containsExactly(p + "a_b");
    }

    @Test
    @DisplayName("이름(display_name)은 찾지 않음")
    void usernameOnly() {
        long named = user(p + "kim");
        jdbc.update("UPDATE users SET display_name = ? WHERE id = ?", p + "special", named);

        assertThat(names(p + "special")).isEmpty();
    }

    @Test
    @DisplayName("정상(ACTIVE)이 아닌 회원은 빠짐")
    void activeOnly() {
        user(p + "active");
        String[][] inactive = {
                {"SUSPENDED", "suspended"}, {"BANNED", "banned"}, {"WITHDRAWN_PENDING", "pending"}, {"WITHDRAWN", "withdrawn"}};
        for (String[] row : inactive) {
            long id = user(p + row[1]);
            jdbc.update("UPDATE users SET status = ? WHERE id = ?", row[0], id);
        }

        assertThat(names(p)).containsExactly(p + "active", p + "viewer");
    }

    @Test
    @DisplayName("내가 차단한 회원과 나를 차단한 회원은 빠지고, 남끼리의 차단은 상관없음")
    void excludesBlocksBothWays() {
        long blockedByMe = user(p + "blocked");
        long blockingMe = user(p + "blocking");
        long other = user(p + "other");
        long stranger = user(p + "stranger");
        block(viewer, blockedByMe);
        block(blockingMe, viewer);
        block(other, stranger);

        assertThat(names(p)).containsExactly(p + "other", p + "stranger", p + "viewer");
    }

    @Test
    @DisplayName("팔로우 여부와 본인 여부를 프로필과 같이 채움")
    void followingAndMe() {
        long followed = user(p + "followed");
        user(p + "notfollow");
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", viewer, followed);

        List<UserProfile> found = search.search(viewer, p);

        assertThat(found).extracting(UserProfile::username, UserProfile::following, UserProfile::me, UserProfile::blocked)
                .containsExactly(
                        Tuple.tuple(p + "followed", true, false, false),
                        Tuple.tuple(p + "notfollow", false, false, false),
                        Tuple.tuple(p + "viewer", false, true, false));
    }

    @Test
    @DisplayName("최대 50명")
    void limit() {
        for (int i = 0; i < 55; i++) {
            user(p + "u" + String.format("%02d", i));
        }

        List<String> found = names(p + "u");

        assertThat(found).hasSize(UserSearchUseCase.MAX_RESULTS);
        assertThat(found.get(0)).isEqualTo(p + "u00");
        assertThat(found.get(49)).isEqualTo(p + "u49");
    }

    private List<String> names(String query) {
        return search.search(viewer, query).stream().map(UserProfile::username).toList();
    }

    private long user(String username) {
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private void block(long blocker, long blocked) {
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blocker, blocked);
    }

    private static String randomLetters(int length) {
        String hex = UUID.randomUUID().toString().replace("-", "");
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < length; i++) {
            letters.append((char) ('a' + Character.digit(hex.charAt(i), 16)));
        }
        return letters.toString();
    }
}
