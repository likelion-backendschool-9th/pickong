package com.pickong.collection.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 컬렉션 순서 (#584): PUT /collections/reorder와, 그 순서로 보이는 GET /collections · GET /users/{username}/collections.
 * 새 컬렉션은 맨 아래(sort_order 시퀀스 기본값)에 붙습니다. 실제 DB로 정렬 · 잠금 · 번호 다시 매기기를 확인합니다. 테스트마다 롤백합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionOrderIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private String myName;
    private long other;

    @BeforeEach
    void setUp() {
        myName = randomUsername();
        me = insertUser(myName);
        other = insertUser(randomUsername());
    }

    @Test
    @DisplayName("새 컬렉션은 맨 아래에 붙는다 (API로 만든 것 · DB에 바로 넣은 것 모두)")
    void newCollectionsGoLast() throws Exception {
        insertCollection(me, "첫째", "PRIVATE");
        insertCollection(me, "둘째", "PRIVATE");
        mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"셋째\"}"))
                .andExpect(status().isCreated());

        mine().andExpect(status().isOk()).andExpect(jsonPath("$[*].title", contains("첫째", "둘째", "셋째")));
    }

    @Test
    @DisplayName("순서를 저장하면 응답 · 내 목록 · 프로필 탭이 같은 순서이고, 그 뒤 만든 컬렉션은 맨 아래")
    void reorderAppliesEverywhere() throws Exception {
        Ref a = insertCollection(me, "A", "PUBLIC");
        Ref b = insertCollection(me, "B", "PRIVATE");
        Ref c = insertCollection(me, "C", "PUBLIC");

        reorder(me, c, a, b)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("C", "A", "B")))
                .andExpect(jsonPath("$[0].isMine").value(true));
        mine().andExpect(jsonPath("$[*].title", contains("C", "A", "B")));
        profile(me).andExpect(jsonPath("$[*].title", contains("C", "A", "B")));
        // 남이 보면 볼 수 있는 것(전체 공개)만, 순서는 주인이 정한 그대로
        profile(other).andExpect(jsonPath("$[*].title", contains("C", "A")));

        insertCollection(me, "D", "PRIVATE");
        mine().andExpect(jsonPath("$[*].title", contains("C", "A", "B", "D")));
    }

    @Test
    @DisplayName("보내지 않은 컬렉션은 기존 순서대로 뒤에 붙고, 남의 · 삭제된 컬렉션 · 형식이 틀린 id · 중복은 건너뛴다")
    void partialAndInvalidIds() throws Exception {
        Ref a = insertCollection(me, "A", "PRIVATE");
        Ref b = insertCollection(me, "B", "PRIVATE");
        Ref c = insertCollection(me, "C", "PRIVATE");
        Ref deleted = insertCollection(me, "지움", "PRIVATE");
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted.id());
        Ref others = insertCollection(other, "남의 것", "PUBLIC");
        int othersOrder = sortOrder(others);

        reorderRaw(me, "[\"" + others.publicId() + "\",\"not-a-uuid\",\"" + deleted.publicId() + "\",\""
                + c.publicId() + "\",\"" + c.publicId() + "\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("C", "A", "B")));
        mine().andExpect(jsonPath("$[*].title", contains("C", "A", "B")));
        assertThat(sortOrder(others)).isEqualTo(othersOrder);
    }

    @Test
    @DisplayName("관리자 숨김 컬렉션은 목록에 없으므로 순서를 바꾸면 맨 뒤로 가고, 숨김이 풀리면 맨 아래에 보인다")
    void hiddenGoesLast() throws Exception {
        Ref a = insertCollection(me, "A", "PRIVATE");
        Ref hidden = insertCollection(me, "숨김", "PRIVATE");
        Ref b = insertCollection(me, "B", "PRIVATE");
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());

        reorder(me, b, a).andExpect(jsonPath("$[*].title", contains("B", "A")));
        jdbc.update("UPDATE collections SET hidden_at = NULL WHERE id = ?", hidden.id());
        mine().andExpect(jsonPath("$[*].title", contains("B", "A", "숨김")));
    }

    @Test
    @DisplayName("다시 번호를 매겨도 그 뒤 새 컬렉션은 맨 아래 (번호가 0부터 다시 시작해도 겹치지 않음)")
    void renumberKeepsNewLast() throws Exception {
        Ref a = insertCollection(me, "A", "PRIVATE");
        Ref b = insertCollection(me, "B", "PRIVATE");
        reorder(me, b, a).andExpect(status().isOk());
        assertThat(List.of(sortOrder(b), sortOrder(a))).containsExactly(0, 1);

        insertCollection(me, "C", "PRIVATE");
        mine().andExpect(jsonPath("$[*].title", contains("B", "A", "C")));
    }

    @Test
    @DisplayName("빈 목록 · 본문 없음은 400 NO_COLLECTION_SELECTED, 로그인하지 않으면 401")
    void errors() throws Exception {
        insertCollection(me, "A", "PRIVATE");
        reorderRaw(me, "[]").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("NO_COLLECTION_SELECTED"));
        mvc.perform(put("/api/v1/collections/reorder").servletPath("/api/v1").with(csrf()).with(authentication(member(me))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_COLLECTION_SELECTED"));
        mvc.perform(put("/api/v1/collections/reorder").servletPath("/api/v1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"collectionIds\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    private record Ref(long id, String publicId) {
    }

    private ResultActions mine() throws Exception {
        return mvc.perform(get("/api/v1/collections").servletPath("/api/v1").with(authentication(member(me))));
    }

    private ResultActions profile(long viewer) throws Exception {
        return mvc.perform(get("/api/v1/users/" + myName + "/collections").servletPath("/api/v1")
                .with(authentication(member(viewer))));
    }

    private ResultActions reorder(long userId, Ref... order) throws Exception {
        return reorderRaw(userId, Arrays.stream(order).map(r -> "\"" + r.publicId() + "\"")
                .collect(Collectors.joining(",", "[", "]")));
    }

    private ResultActions reorderRaw(long userId, String idsJson) throws Exception {
        return mvc.perform(put("/api/v1/collections/reorder").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"collectionIds\":" + idsJson + "}"));
    }

    private int sortOrder(Ref collection) {
        return jdbc.queryForObject("SELECT sort_order FROM collections WHERE id = ?", Integer.class, collection.id());
    }

    private static String randomUsername() {
        return "o" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private long insertUser(String username) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    /** sort_order는 넣지 않습니다(DB 기본값으로 맨 아래). */
    private Ref insertCollection(long ownerId, String title, String visibility) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility) VALUES (?, ?, ?)
                RETURNING id, CAST(public_id AS TEXT) AS public_id
                """, (rs, n) -> new Ref(rs.getLong("id"), rs.getString("public_id")), ownerId, title, visibility);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
