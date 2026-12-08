package com.pickong.collection.adapter.in.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /collections/{collectionId}/versions · /versions/{versionNo} (#290 · #291): 소유자 전용 판매 버전 조회.
 * 버전 행은 구매 승인에서만 생기므로 여기서는 SQL로 넣습니다. 완성 검사 트리거는 커밋 때 도는데 테스트는 롤백합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionVersionIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long owner;
    private long viewer;

    @BeforeEach
    void setUp() {
        owner = insertUser();
        viewer = insertUser();
    }

    @Test
    @DisplayName("목록: 최신 버전부터, 장소는 빼고 번호 · 제목 · 설명 · 장소 수 · 만든 시각")
    void listsNewestFirst() throws Exception {
        Ref c = insertCollection(owner, "PUBLIC", 1900);
        long place = insertPlace("성수 카페");
        insertVersion(c.id(), 1, "처음 판매", null, place);
        insertVersion(c.id(), 2, "장소 추가", "설명 바꿈", place, insertPlace("서울숲 빵집"));

        versions(owner, c.publicId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].versionNo").value(2))
                .andExpect(jsonPath("$[0].title").value("장소 추가"))
                .andExpect(jsonPath("$[0].description").value("설명 바꿈"))
                .andExpect(jsonPath("$[0].placeCount").value(2))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].places").doesNotExist())
                .andExpect(jsonPath("$[1].versionNo").value(1))
                .andExpect(jsonPath("$[1].description").isEmpty());
    }

    @Test
    @DisplayName("목록: 판매된 적 없으면 빈 배열, 지금 무료 · 관리자 숨김이어도 소유자는 예전 버전을 봄")
    void emptyAndFormerlyPaid() throws Exception {
        Ref never = insertCollection(owner, "PRIVATE", null);
        versions(owner, never.publicId()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        Ref former = insertCollection(owner, "PUBLIC", null);
        insertVersion(former.id(), 1, "예전 판매", null, insertPlace("카페"));
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", former.id());
        versions(owner, former.publicId()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        version(owner, former.publicId(), "1").andExpect(status().isOk());
    }

    @Test
    @DisplayName("상세: 구매 당시 핀 · 장소(순서 · 공개 id · 좌표 · 전화 · 설명 · 영업시간), 원본이 바뀌어도 그대로")
    void detailKeepsSnapshot() throws Exception {
        Ref c = insertCollection(owner, "PUBLIC", 1900);
        long first = insertPlace("성수 카페");
        long second = insertPlace("서울숲 빵집");
        jdbc.update("UPDATE places SET image_url = 'https://cdn.example/admin-places/a.jpg' WHERE id = ?", first);
        insertVersion(c.id(), 1, "판매 제목", "판매 설명", first, second);
        // 상세(전화 · 설명 · 영업시간)가 있는 장소는 2번 버전으로 따로 넣습니다
        insertVersionWithDetails(c.id(), 2, first);
        jdbc.update("UPDATE places SET name = '이름 바뀜', image_url = 'https://cdn.example/admin-places/b.jpg' WHERE id = ?",
                first);

        version(owner, c.publicId(), "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(1))
                .andExpect(jsonPath("$.title").value("판매 제목"))
                .andExpect(jsonPath("$.description").value("판매 설명"))
                .andExpect(jsonPath("$.pinColor").value("GREEN"))
                .andExpect(jsonPath("$.pinIcon").value("☕"))
                .andExpect(jsonPath("$.placeCount").value(2))
                .andExpect(jsonPath("$.places.length()").value(2))
                .andExpect(jsonPath("$.places[0].position").value(0))
                .andExpect(jsonPath("$.places[0].placeId").value(placePublicId(first)))
                .andExpect(jsonPath("$.places[0].name").value("성수 카페"))
                .andExpect(jsonPath("$.places[0].lat").value(37.5))
                .andExpect(jsonPath("$.places[0].lng").value(127.0))
                .andExpect(jsonPath("$.places[0].category").value("CAFE"))
                .andExpect(jsonPath("$.places[0].phone").isEmpty())
                .andExpect(jsonPath("$.places[0].businessHours.length()").value(0))
                .andExpect(jsonPath("$.places[0].imageUrl").value("https://cdn.example/admin-places/a.jpg"))
                .andExpect(jsonPath("$.places[1].name").value("서울숲 빵집"))
                .andExpect(jsonPath("$.places[1].imageUrl").isEmpty())
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.contentFingerprint").doesNotExist());

        version(owner, c.publicId(), "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].phone").value("02-123-4567"))
                .andExpect(jsonPath("$.places[0].description").value("넓은 창가"))
                .andExpect(jsonPath("$.places[0].businessHours.length()").value(2))
                .andExpect(jsonPath("$.places[0].businessHours[0].dayOfWeek").value(0))
                .andExpect(jsonPath("$.places[0].businessHours[0].closed").value(true))
                .andExpect(jsonPath("$.places[0].businessHours[1].openTime").value(600))
                .andExpect(jsonPath("$.places[0].businessHours[1].closeTime").value(1320));
    }

    @ParameterizedTest
    @ValueSource(strings = {"3", "0", "-1", "01", "+1", "1.0", "abc", "99999999999"})
    @DisplayName("상세: 없는 번호 · 형식이 틀린 번호는 404 COLLECTION_VERSION_NOT_FOUND")
    void unknownVersion(String versionNo) throws Exception {
        Ref c = insertCollection(owner, "PUBLIC", 1900);
        insertVersion(c.id(), 1, "판매", null, insertPlace("카페"));

        version(owner, c.publicId(), versionNo)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_VERSION_NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 컬렉션의 번호는 보이지 않음")
    void versionBelongsToCollection() throws Exception {
        Ref sold = insertCollection(owner, "PUBLIC", 1900);
        insertVersion(sold.id(), 1, "판매", null, insertPlace("카페"));
        Ref other = insertCollection(owner, "PUBLIC", 1900);

        version(owner, other.publicId(), "1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_VERSION_NOT_FOUND"));
    }

    @Test
    @DisplayName("남의 컬렉션: 볼 수 있으면 403 COLLECTION_VERSIONS_OWNER_ONLY, 볼 수 없으면 404")
    void ownerOnly() throws Exception {
        Ref open = insertCollection(owner, "PUBLIC", 1900);
        insertVersion(open.id(), 1, "판매", null, insertPlace("카페"));
        Ref closed = insertCollection(owner, "PRIVATE", null);

        versions(viewer, open.publicId())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COLLECTION_VERSIONS_OWNER_ONLY"));
        version(viewer, open.publicId(), "1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COLLECTION_VERSIONS_OWNER_ONLY"));
        versions(viewer, closed.publicId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
    }

    @Test
    @DisplayName("구매자도 소유자가 아니면 403 (구매자는 /me/purchases/{id}/snapshot)")
    void buyerIsNotOwner() throws Exception {
        Ref c = insertCollection(owner, "PUBLIC", 1900);
        long versionId = insertVersion(c.id(), 1, "판매", null, insertPlace("카페"));
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, 1900, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + UUID.randomUUID(), viewer, c.id());
        jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 1900, 0.10, 190, 'ACTIVE', now(), now())
                """, c.id(), viewer, owner, paymentId, versionId);

        version(viewer, c.publicId(), "1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COLLECTION_VERSIONS_OWNER_ONLY"));
    }

    @Test
    @DisplayName("삭제된 컬렉션 · 형식이 틀린 id는 소유자도 404, 비로그인은 401")
    void deletedAndAnonymous() throws Exception {
        Ref c = insertCollection(owner, "PUBLIC", 1900);
        insertVersion(c.id(), 1, "판매", null, insertPlace("카페"));

        mvc.perform(get("/api/v1/collections/" + c.publicId() + "/versions/1").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
        versions(owner, "not-a-uuid").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));

        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", c.id());
        versions(owner, c.publicId()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
        version(owner, c.publicId(), "1").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
    }

    // ── helpers ─────────────────────────────────────────

    private record Ref(long id, String publicId) {
    }

    private ResultActions versions(long userId, String publicId) throws Exception {
        return mvc.perform(get("/api/v1/collections/" + publicId + "/versions").servletPath("/api/v1")
                .with(authentication(member(userId))));
    }

    private ResultActions version(long userId, String publicId, String versionNo) throws Exception {
        return mvc.perform(get("/api/v1/collections/" + publicId + "/versions/" + versionNo).servletPath("/api/v1")
                .with(authentication(member(userId))));
    }

    private long insertUser() {
        String username = "v" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private Ref insertCollection(long ownerId, String visibility, Integer price) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, price, sale_enabled)
                VALUES (?, '지금 제목', ?, ?, ?)
                RETURNING id, CAST(public_id AS TEXT) AS public_id
                """, (rs, n) -> new Ref(rs.getLong("id"), rs.getString("public_id")),
                ownerId, visibility, price, price != null);
    }

    private long insertPlace(String name) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC')
                RETURNING id
                """, Long.class, name);
    }

    private String placePublicId(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    private long insertVersion(long collectionId, int versionNo, String title, String description, long... placeIds) {
        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, description, place_count, pin_color, pin_icon,
                    fingerprint_version, content_fingerprint
                ) VALUES (?, ?, ?, ?, ?, 'GREEN', '☕', 1, decode(repeat(?, 32), 'hex')) RETURNING id
                """, Long.class, collectionId, versionNo, title, description, placeIds.length,
                String.format("%02x", versionNo));
        for (int position = 0; position < placeIds.length; position++) {
            insertVersionPlace(versionId, placeIds[position], position, null);
        }
        return versionId;
    }

    private void insertVersionWithDetails(long collectionId, int versionNo, long placeId) {
        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, ?, '상세 포함', 1, 'LIME', 1, decode(repeat('cd', 32), 'hex')) RETURNING id
                """, Long.class, collectionId, versionNo);
        insertVersionPlace(versionId, placeId, 0, """
                {"phone": "02-123-4567", "description": "넓은 창가", "businessHours": [
                  {"dayOfWeek": 0, "openTime": 0, "closeTime": 0, "closed": true},
                  {"dayOfWeek": 1, "openTime": 600, "closeTime": 1320, "closed": false}]}
                """);
    }

    private void insertVersionPlace(long versionId, long placeId, int position, String details) {
        jdbc.update("""
                INSERT INTO collection_version_places (
                    version_id, place_id, place_public_id, position, place_name, address, location, category,
                    detail_snapshot, image_url
                )
                SELECT ?, p.id, p.public_id, ?, p.name, p.address, p.location, p.category, CAST(? AS jsonb), p.image_url
                  FROM places p WHERE p.id = ?
                """, versionId, position, details, placeId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
