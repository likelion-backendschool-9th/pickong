package com.pickong.collection.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.application.service.CollectionVersionService;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.error.BusinessException;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * GET · POST /collections: 실제 보안 필터, JPA 저장(V52 컬럼 · CHECK 포함), 목록 SQL(CollectionQueryAdapter)을 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    SavedPlaceCommandUseCase savedPlaces;

    @Autowired
    CollectionVersionService versionService;

    @Autowired
    CollectionVersionPersistencePort versions;

    @Autowired
    CollectionQueryPort collectionQuery;

    private long me;
    private String myName;
    private long other;
    private final List<Long> fixtureAdmins = new ArrayList<>();
    private final List<Long> fixtureGrades = new ArrayList<>();

    @BeforeEach
    void setUp() {
        myName = randomUsername();
        me = insertUser(myName, "서연");
        other = insertUser(randomUsername(), null);
    }

    /**
     * 커밋하는 판매·스냅샷 테스트가 불변 버전 행을 남기면 다른 테스트의 DELETE FROM users가 막힙니다.
     * 트리거를 끈 삭제는 이 정리에서만 하고, 테스트 본문의 불변성 검증은 그대로 둡니다.
     */
    @AfterEach
    void removeCommittedFixtures() {
        if (me == 0 || TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        jdbc.execute("ALTER TABLE collection_version_places DISABLE TRIGGER collection_immutable_version_places");
        jdbc.execute("ALTER TABLE collection_versions DISABLE TRIGGER collection_immutable_versions");
        try {
            jdbc.update("""
                    DELETE FROM collection_version_places
                     WHERE version_id IN (
                       SELECT v.id FROM collection_versions v
                       JOIN collections c ON c.id = v.collection_id
                      WHERE c.owner_id IN (?, ?))
                    """, me, other);
            jdbc.update("""
                    DELETE FROM collection_versions
                     WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))
                    """, me, other);
        } finally {
            jdbc.execute("ALTER TABLE collection_version_places ENABLE TRIGGER collection_immutable_version_places");
            jdbc.execute("ALTER TABLE collection_versions ENABLE TRIGGER collection_immutable_versions");
        }
        List<Long> placeIds = jdbc.queryForList("""
                SELECT place_id FROM collection_places
                 WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))
                UNION
                SELECT place_id FROM saved_places WHERE user_id IN (?, ?)
                """, Long.class, me, other, me, other);
        jdbc.update("DELETE FROM collection_places WHERE collection_id IN (SELECT id FROM collections WHERE owner_id IN (?, ?))", me, other);
        jdbc.update("DELETE FROM collections WHERE owner_id IN (?, ?)", me, other);
        jdbc.update("DELETE FROM saved_places WHERE user_id IN (?, ?)", me, other);
        placeIds.forEach(id -> jdbc.update("DELETE FROM places WHERE id = ?", id));
        jdbc.update("DELETE FROM creators WHERE user_id IN (?, ?)", me, other);
        jdbc.update("DELETE FROM creator_applications WHERE user_id IN (?, ?)", me, other);
        fixtureGrades.forEach(id -> jdbc.update("DELETE FROM creator_grades WHERE id = ?", id));
        fixtureAdmins.forEach(id -> jdbc.update("DELETE FROM admins WHERE id = ?", id));
        jdbc.update("DELETE FROM user_terms_agreements WHERE user_id IN (?, ?)", me, other);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", me, other);
    }

    // ── POST /collections ──────────────────────────────

    @Test
    @DisplayName("만들기: 201, 프론트 CollectionDto 모양, 공백 정리 · DB 저장")
    void create() throws Exception {
        String myPublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM users WHERE id = ?", String.class, me);

        String body = create(me, """
                {"title":"  성수 카페  ","description":"조용한 곳","visibility":"PUBLIC","pinColor":"GREEN","price":null}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.owner.id").value(myPublicId))
                .andExpect(jsonPath("$.owner.username").value(myName))
                .andExpect(jsonPath("$.owner.nickname").value("서연"))
                .andExpect(jsonPath("$.title").value("성수 카페"))
                .andExpect(jsonPath("$.description").value("조용한 곳"))
                .andExpect(jsonPath("$.coverImageUrl").value(nullValue()))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.pinColor").value("GREEN"))
                .andExpect(jsonPath("$.placeCount").value(0))
                .andExpect(jsonPath("$.isMine").value(true))
                .andExpect(jsonPath("$.price").value(nullValue()))
                .andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.isLocked").value(false))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT owner_id, title, description, visibility, pin_color, is_listed, price, place_count FROM collections WHERE public_id = ?::uuid",
                id);
        assertThat(row).containsEntry("owner_id", me)
                .containsEntry("title", "성수 카페")
                .containsEntry("description", "조용한 곳")
                .containsEntry("visibility", "PUBLIC")
                .containsEntry("pin_color", "GREEN")
                .containsEntry("is_listed", true)
                .containsEntry("place_count", 0);
        assertThat(row.get("price")).isNull();
    }

    @Test
    @DisplayName("만들기: 이름만 보내면 비공개 · GREEN(ERD 기본값), 빈 설명은 null")
    void createWithTitleOnly() throws Exception {
        create(me, "{\"title\":\"제주 노을\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.pinColor").value("GREEN"))
                .andExpect(jsonPath("$.description").value(nullValue()));
        // 바텀시트(CollectionPicker)가 보내는 모양
        create(me, "{\"title\":\"새 컬렉션\",\"description\":\"\",\"visibility\":\"PRIVATE\",\"pinColor\":\"LIME\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(nullValue()));
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', value = {
            "{}                                               | NO_TITLE",
            "{\"title\":\"   \"}                              | NO_TITLE",
            "{\"title\":\"0123456789012345678901234567890\"}  | TITLE_TOO_LONG",
            "{\"title\":\"a\",\"visibility\":\"FRIENDS\"}     | INVALID_VISIBILITY",
            "{\"title\":\"a\",\"pinColor\":\"RED\"}           | INVALID_PIN_COLOR",
            "{\"title\":\"a\",\"price\":550}                 | INVALID_COLLECTION_PRICE",
    })
    @DisplayName("만들기: 잘못된 입력은 400과 코드, 저장하지 않음")
    void createRejects(String body, String code) throws Exception {
        create(me, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collections WHERE owner_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("만들기: 설명 200자 초과는 400 DESCRIPTION_TOO_LONG")
    void createRejectsLongDescription() throws Exception {
        create(me, "{\"title\":\"a\",\"description\":\"" + "가".repeat(201) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DESCRIPTION_TOO_LONG"));
    }

    @Test
    @DisplayName("만들기: 로그인하지 않으면 401, CSRF 헤더가 없으면 403")
    void createRequiresLoginAndCsrf() throws Exception {
        mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/collections").servletPath("/api/v1").with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("DB 기본값은 ERD와 같다 (V52): 비공개 · 탐색 노출 · GREEN, 표지 · 핀 아이콘 없음")
    void databaseDefaultsFollowErd() {
        long id = jdbc.queryForObject("INSERT INTO collections (owner_id, title) VALUES (?, 'raw') RETURNING id", Long.class, me);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT visibility, is_listed, pin_color, pin_icon, cover_media_id, place_count FROM collections WHERE id = ?", id);
        assertThat(row).containsEntry("visibility", "PRIVATE")
                .containsEntry("is_listed", true)
                .containsEntry("pin_color", "GREEN")
                .containsEntry("place_count", 0);
        assertThat(row.get("pin_icon")).isNull();
        assertThat(row.get("cover_media_id")).isNull();
    }

    // ── GET /collections ───────────────────────────────

    @Test
    @DisplayName("내 목록: 공개 범위와 관계없이 내 것만 내가 정한 순서(새 것은 맨 아래, #584), 삭제 · 관리자 숨김은 뺌")
    void myCollections() throws Exception {
        insertCollection(me, "공개", "PUBLIC", "2026-11-01T00:00:00Z");
        insertCollection(me, "팔로워", "FOLLOWERS", "2026-11-02T00:00:00Z");
        insertCollection(me, "비공개", "PRIVATE", "2026-11-03T00:00:00Z");
        long deleted = insertCollection(me, "삭제", "PUBLIC", "2026-11-04T00:00:00Z");
        long hidden = insertCollection(me, "숨김", "PUBLIC", "2026-11-05T00:00:00Z");
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted);
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden);
        insertCollection(other, "남의 공개", "PUBLIC", "2026-11-06T00:00:00Z");

        list(me)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("공개", "팔로워", "비공개")))
                .andExpect(jsonPath("$[*].isMine", contains(true, true, true)))
                .andExpect(jsonPath("$[0].owner.username").value(myName));
    }

    @Test
    @DisplayName("내 목록: 방금 만든 컬렉션이 맨 아래에 보임 (#584)")
    void createdCollectionAppearsLast() throws Exception {
        insertCollection(me, "예전 것", "PUBLIC", "2026-11-01T00:00:00Z");
        create(me, "{\"title\":\"새 것\"}").andExpect(status().isCreated());

        list(me).andExpect(jsonPath("$[*].title", contains("예전 것", "새 것")));
    }

    @Test
    @DisplayName("내 목록: 없으면 빈 배열, 로그인하지 않으면 401")
    void emptyAndRequiresLogin() throws Exception {
        list(me).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/collections").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
    }


    @ParameterizedTest
    @ValueSource(strings = {"400", "50100", "550", "0", "-500", "\"500\"", "500.0", "true", "2147483648"})
    void rejectsInvalidPricesOnBothWriteRoutes(String value) throws Exception {
        create(me, "{\"title\":\"a\",\"visibility\":\"PUBLIC\",\"price\":" + value + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COLLECTION_PRICE"));
        String id = collectionId(create(me, "{\"title\":\"a\"}"));
        update(id, "{\"price\":" + value + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COLLECTION_PRICE"));
    }

    @Test
    void paidDraftAndPriceChangesUseSellerQualification() throws Exception {
        String body = "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}";
        create(me, body).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CREATOR_SELLING_NOT_ALLOWED"));
        long application = creatorApplication();
        create(me, body).andExpect(status().isForbidden());
        long creator = approve(application);
        String id = collectionId(create(me, body).andExpect(jsonPath("$.saleStatus").value("PAUSED")));
        update(id, "{\"price\":50000}").andExpect(status().isOk()).andExpect(jsonPath("$.price").value(50000));
        update(id, "{\"visibility\":\"FOLLOWERS\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAID_COLLECTION_REQUIRES_PUBLIC"));
        jdbc.update("UPDATE creators SET status = 'SUSPENDED' WHERE id = ?", creator);
        entities.clear();
        update(id, "{\"price\":600}").andExpect(status().isForbidden());
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isForbidden());
        update(id, "{\"saleStatus\":\"PAUSED\"}").andExpect(status().isOk()).andExpect(jsonPath("$.price").value(50000));
        update(id, "{\"title\":\"updated\"}").andExpect(status().isOk()).andExpect(jsonPath("$.price").value(50000));
        update(id, "{\"price\":null,\"visibility\":\"PRIVATE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("FREE")).andExpect(jsonPath("$.price").value(nullValue()));
        assertThat(enabled(id)).isFalse();
        update(id, "{\"saleStatus\":\"PAUSED\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COLLECTION_SALE_STATUS"));
        update(id, "{\"saleStatus\":\"FREE\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COLLECTION_SALE_STATUS"));
        update(id, "{\"price\":null,\"saleStatus\":\"ON_SALE\"}").andExpect(status().isBadRequest());
    }

    @Test
    void onlyPublicAvailablePlacesCountAndRestoringLocationsDoesNotResumeSales() throws Exception {
        approve(creatorApplication());
        String id = collectionId(create(me, "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        addPlace(id, "PUBLIC", false);
        addPlace(id, "PUBLIC", false);
        addPlace(id, "PRIVATE", false);
        addPlace(id, "PUBLIC", true);
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COLLECTION_NOT_READY_FOR_SALE"));
        long third = addPlace(id, "PUBLIC", false);
        update(id, "{\"saleStatus\":\"ON_SALE\",\"isListed\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("ON_SALE")).andExpect(jsonPath("$.isListed").value(false));
        mvc.perform(get("/api/v1/collections/" + id).servletPath("/api/v1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canPurchase").value(false))
                .andExpect(jsonPath("$.isPurchased").value(false)).andExpect(jsonPath("$.isLocked").value(true));
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", third);
        assertThat(enabled(id)).isFalse();
        jdbc.update("UPDATE places SET deleted_at = NULL WHERE id = ?", third);
        entities.clear();
        list(me).andExpect(jsonPath("$[0].saleStatus").value("PAUSED"));
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("ON_SALE"));
        String place = jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, third);
        update(id, "{\"removePlaceIds\":[\"" + place + "\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("PAUSED"));
        assertThat(enabled(id)).isFalse();
    }

    @Test
    void deletingSavedPlaceClearsSaleIntentAndAddingOneDoesNotRestoreIt() throws Exception {
        approve(creatorApplication());
        String id = collectionId(create(me, "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        addPlace(id, "PUBLIC", false);
        addPlace(id, "PUBLIC", false);
        long third = addPlace(id, "PUBLIC", false);
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        long saved = jdbc.queryForObject("SELECT id FROM saved_places WHERE user_id = ? AND place_id = ?",
                Long.class, me, third);
        savedPlaces.delete(me, List.of(saved));
        assertThat(enabled(id)).isFalse();
        addPlace(id, "PUBLIC", false);
        entities.clear();
        list(me).andExpect(jsonPath("$[0].saleStatus").value("PAUSED"));
    }

    @Test
    void restoredQualificationMembershipAndModerationRequireExplicitResumption() throws Exception {
        long creator = approve(creatorApplication());
        String id = collectionId(create(me, "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        for (int i = 0; i < 3; i++) {
            addPlace(id, "PUBLIC", false);
        }
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        jdbc.update("UPDATE creators SET status = 'SUSPENDED' WHERE id = ?", creator);
        jdbc.update("UPDATE creators SET status = 'APPROVED' WHERE id = ?", creator);
        assertThat(enabled(id)).isFalse();
        entities.clear();
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        jdbc.update("UPDATE users SET status = 'BANNED' WHERE id = ?", me);
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", me);
        assertThat(enabled(id)).isFalse();
        entities.clear();
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        jdbc.update("UPDATE collections SET hidden_at = now() WHERE public_id = ?::uuid", id);
        entities.clear();
        update(id, "{\"saleStatus\":\"PAUSED\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COLLECTION_HIDDEN"));
        jdbc.update("UPDATE collections SET hidden_at = NULL WHERE public_id = ?::uuid", id);
        assertThat(enabled(id)).isFalse();
        entities.clear();
        list(me).andExpect(jsonPath("$[0].saleStatus").value("PAUSED"));
    }


    @ParameterizedTest
    @ValueSource(strings = {"price", "qualification", "remove", "hide", "delete"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void sellerStartReadsTheCommittedConcurrentChange(String change) throws Exception {
        long creator = approve(creatorApplication());
        String id = collectionId(create(me, "{\"title\":\"racing\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        addPlace(id, "PUBLIC", false);
        addPlace(id, "PUBLIC", false);
        long third = addPlace(id, "PUBLIC", false);
        String placeId = jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, third);

        var written = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var writer = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                try {
                    switch (change) {
                        case "price" -> update(id, "{\"price\":700}").andExpect(status().isOk());
                        case "qualification" -> jdbc.update("UPDATE creators SET status = 'SUSPENDED' WHERE id = ?", creator);
                        case "remove" -> update(id, "{\"removePlaceIds\":[\"" + placeId + "\"]}")
                                .andExpect(status().isOk());
                        case "hide" -> jdbc.update("UPDATE collections SET hidden_at = now() WHERE public_id = ?::uuid", id);
                        case "delete" -> jdbc.update("UPDATE collections SET deleted_at = now() WHERE public_id = ?::uuid", id);
                        default -> throw new IllegalArgumentException(change);
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                written.countDown();
                await(commit);
            }));
            try {
                await(written);
                var starter = executor.submit(() -> update(id, "{\"saleStatus\":\"ON_SALE\"}"));
                awaitDatabaseLock();
                commit.countDown();
                writer.get(10, TimeUnit.SECONDS);
                ResultActions result = starter.get(10, TimeUnit.SECONDS);
                switch (change) {
                    case "price" -> result.andExpect(status().isOk()).andExpect(jsonPath("$.price").value(700));
                    case "qualification" -> result.andExpect(status().isForbidden());
                    case "remove" -> result.andExpect(status().isConflict());
                    case "hide" -> result.andExpect(status().isBadRequest());
                    case "delete" -> result.andExpect(status().isNotFound());
                    default -> throw new IllegalArgumentException(change);
                }
                assertThat(enabled(id)).isEqualTo(change.equals("price"));
            } finally {
                commit.countDown();
            }
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void lockedPublicPlaceAbortsStartAndRollsBackPrice() throws Exception {
        approve(creatorApplication());
        String id = collectionId(create(me, "{\"title\":\"racing\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        addPlace(id, "PUBLIC", false);
        addPlace(id, "PUBLIC", false);
        long third = addPlace(id, "PUBLIC", false);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var placeWrite = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                jdbc.queryForObject("SELECT id FROM places WHERE id = ? FOR UPDATE", Long.class, third);
                locked.countDown();
                await(release);
                jdbc.update("UPDATE places SET visibility = 'PRIVATE' WHERE id = ?", third);
            }));
            try {
                await(locked);
                update(id, "{\"price\":700,\"saleStatus\":\"ON_SALE\"}").andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value("COLLECTION_SALE_CONFLICT"));
                assertThat(enabled(id)).isFalse();
                assertThat(jdbc.queryForObject("SELECT price FROM collections WHERE public_id = ?::uuid", Integer.class, id))
                        .isEqualTo(500);
            } finally {
                release.countDown();
            }
            placeWrite.get(10, TimeUnit.SECONDS);
        }
    }

    private void awaitDatabaseLock() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                    WHERE datname = current_database() AND cardinality(pg_blocking_pids(pid)) > 0)
                    """, Boolean.class))) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Concurrent sale update did not wait on the database lock");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }


    @Test
    void emptyPlaceLocationIsRejectedBeforeItCanReachASnapshot() throws Exception {
        approve(creatorApplication());
        String id = paidAssembledCollection();
        long place = jdbc.queryForObject("""
                SELECT place_id FROM collection_places cp
                  JOIN collections c ON c.id = cp.collection_id
                 WHERE c.public_id = ?::uuid ORDER BY cp.sort_order LIMIT 1
                """, Long.class, id);
        // 빈 점은 (0, 0)으로 저장될 수 있어 DB가 거절합니다 (V202612080020). 옛 행은 공개 적격 · 스냅샷 조회가 뺍니다.
        assertThatThrownBy(() -> jdbc.update("UPDATE places SET location = ST_GeogFromText('POINT EMPTY') WHERE id = ?", place))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void versionKeepsThePurchaseTimePhotoAndProtectsItsMediaRow() throws Exception {
        approve(creatorApplication());
        String id = paidAssembledCollection();
        Long collection = collectionInternalId(id);
        List<Long> places = jdbc.queryForList("""
                SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order
                """, Long.class, collection);
        long admin = jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES (?, 'fixture', 'OPERATOR', 'ACTIVE') RETURNING id
                """, Long.class, randomUsername());
        long media = jdbc.queryForObject("""
                INSERT INTO media_files (admin_id, status, storage_key, url, purpose)
                VALUES (?, 'UPLOADED', ?, 'https://cdn.example/admin-places/a.jpg', 'ADMIN_PLACE_IMAGE') RETURNING id
                """, Long.class, admin, "admin-places/" + UUID.randomUUID() + ".jpg");
        jdbc.update("UPDATE places SET image_url = 'https://cdn.example/admin-places/a.jpg', image_media_id = ? WHERE id = ?",
                media, places.get(0));
        // 미디어 행이 없는 id(FK 없음)는 사진 주소만 남기고 연결하지 않습니다
        jdbc.update("UPDATE places SET image_url = 'https://img/external.jpg', image_media_id = 999999999 WHERE id = ?",
                places.get(1));
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());

        long version = versionService.createOrReuse(me, UUID.fromString(id));
        entities.clear();
        var snapshot = versions.findLatest(collection).orElseThrow();
        assertThat(snapshot.places()).extracting(CollectionVersionPlace::imageUrl)
                .containsExactly("https://cdn.example/admin-places/a.jpg", "https://img/external.jpg", null);
        assertThat(snapshot.places()).extracting(CollectionVersionPlace::imageMediaId).containsExactly(media, null, null);

        // 관리자가 사진을 바꿔도 구매 버전은 그대로이고, 다음 구매는 새 버전
        jdbc.update("UPDATE places SET image_url = 'https://cdn.example/admin-places/b.jpg', image_media_id = NULL WHERE id = ?",
                places.get(0));
        assertThat(versionService.createOrReuse(me, UUID.fromString(id))).isNotEqualTo(version);
        assertThat(jdbc.queryForObject("SELECT image_url FROM collection_version_places WHERE version_id = ? AND position = 0",
                String.class, version)).isEqualTo("https://cdn.example/admin-places/a.jpg");
        // 구매 버전이 가리키는 미디어 행은 지울 수 없음
        assertThatThrownBy(() -> jdbc.update("DELETE FROM media_files WHERE id = ?", media))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void versionCopiesPublicContentOnlyAndRetainsItThroughSourceChanges() throws Exception {
        approve(creatorApplication());
        String id = paidAssembledCollection();
        Long collection = collectionInternalId(id);
        Long first = jdbc.queryForObject("""
                SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order LIMIT 1
                """, Long.class, collection);
        long privatePlace = addPlace(id, "PRIVATE", false);
        long deletedPlace = addPlace(id, "PUBLIC", true);
        jdbc.update("""
                UPDATE places SET name = 'Original visible name', address = 'Original visible address',
                    phone = 'PUBLIC_PHONE', description = 'PUBLIC_DESCRIPTION', image_url = 'https://img/place-photo',
                    location = ST_SetSRID(ST_MakePoint(127.12345678901234, 0.000000000000000001), 4326)::geography
                WHERE id = ?
                """, first);
        jdbc.update("INSERT INTO place_business_hours(place_id,day_of_week,open_time,close_time,is_closed) VALUES (?,1,60,120,false)", first);
        jdbc.update("UPDATE saved_places SET memo = 'PRIVATE_MEMO_SENTINEL' WHERE user_id = ? AND place_id = ?", me, first);
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());

        long a = versionService.createOrReuse(me, UUID.fromString(id));
        entities.clear();
        CollectionVersion snapshot = versions.findLatest(collection).orElseThrow();
        assertThat(snapshot.id()).isEqualTo(a);
        assertThat(snapshot.versionNo()).isEqualTo(1);
        assertThat(snapshot.placeCount()).isEqualTo(3);
        assertThat(snapshot.places()).extracting(CollectionVersionPlace::placeId).doesNotContain(privatePlace, deletedPlace);
        var original = snapshot.places().getFirst();
        assertThat(original.name()).isEqualTo("Original visible name");
        assertThat(original.address()).isEqualTo("Original visible address");
        assertThat(original.location().latitude()).isEqualTo(0.000000000000000001);
        assertThat(original.details().phone()).isEqualTo("PUBLIC_PHONE");
        assertThat(original.details().businessHours()).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT detail_snapshot::text FROM collection_version_places WHERE version_id = ? AND position = 0",
                String.class, a)).doesNotContain("PRIVATE_MEMO_SENTINEL", "place-photo", "storageKey", "mediaId");
        // 사진은 상세 JSON이 아니라 별도 열(image_url)에 남음 (#352 후속)
        assertThat(original.imageUrl()).isEqualTo("https://img/place-photo");
        assertThat(versionService.createOrReuse(me, UUID.fromString(id))).isEqualTo(a);

        update(id, "{\"price\":700,\"isListed\":false}").andExpect(status().isOk());
        assertThat(versionService.createOrReuse(me, UUID.fromString(id))).isEqualTo(a);
        update(id, "{\"saleStatus\":\"PAUSED\"}").andExpect(status().isOk());
        assertThatThrownBy(() -> versionService.createOrReuse(me, UUID.fromString(id)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CollectionErrorCode.COLLECTION_NOT_ON_SALE));
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        assertThat(versionService.createOrReuse(me, UUID.fromString(id))).isEqualTo(a);

        update(id, "{\"title\":\"B\",\"description\":\"description B\"}").andExpect(status().isOk());
        long b = versionService.createOrReuse(me, UUID.fromString(id));
        assertThat(b).isNotEqualTo(a);
        update(id, "{\"title\":\"draft\",\"description\":\"\"}").andExpect(status().isOk());
        long aAgain = versionService.createOrReuse(me, UUID.fromString(id));
        assertThat(aAgain).isNotIn(a, b);
        assertThat(versions.findLatest(collection).orElseThrow().versionNo()).isEqualTo(3);
        assertThat(versions.findLatest(collection).orElseThrow().contentFingerprint()).isEqualTo(snapshot.contentFingerprint());

        jdbc.update("""
                UPDATE places SET name = 'Modified name', address = 'Modified address', category = 'ETC',
                    location = ST_SetSRID(ST_MakePoint(126, 36), 4326)::geography WHERE id = ?
                """, first);
        jdbc.update("UPDATE collection_places SET sort_order = 99 WHERE collection_id = ? AND place_id = ?", collection, first);
        long changed = versionService.createOrReuse(me, UUID.fromString(id));
        assertThat(changed).isNotEqualTo(aAgain);
        assertThat(versions.findLatest(collection).orElseThrow().places().getLast().name()).isEqualTo("Modified name");
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", first);
        jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", collection);
        assertThat(jdbc.queryForObject("SELECT place_name FROM collection_version_places WHERE version_id = ? AND position = 0",
                String.class, a)).isEqualTo("Original visible name");
        assertThat(jdbc.queryForObject("SELECT title FROM collection_versions WHERE id = ?", String.class, a)).isEqualTo("draft");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_version_places WHERE version_id = ?", Integer.class, a))
                .isEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentIdenticalSnapshotsProduceOneVersion() throws Exception {
        approve(creatorApplication());
        String id = paidAssembledCollection();
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return versionService.createOrReuse(me, UUID.fromString(id));
            });
            var second = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return versionService.createOrReuse(me, UUID.fromString(id));
            });
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
        }
        assertThat(versions.findLatest(collectionInternalId(id)).orElseThrow().versionNo()).isEqualTo(1);
        assertThat(versionCount(id)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"collection", "membership", "order", "delete", "pause", "qualification", "place"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void snapshotConflictsOrReadsCommittedSourceChange(String change) throws Exception {
        long creator = approve(creatorApplication());
        String id = paidAssembledCollection();
        long collection = collectionInternalId(id);
        long target = jdbc.queryForObject("""
                SELECT place_id FROM collection_places WHERE collection_id = ? ORDER BY sort_order LIMIT 1
                """, Long.class, collection);
        addPlace(id, "PUBLIC", false);
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());

        var written = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var writer = executor.submit(() -> transactions.executeWithoutResult(tx -> {
                try {
                    switch (change) {
                        case "collection" -> update(id, "{\"title\":\"Committed title\"}").andExpect(status().isOk());
                        case "membership" -> {
                            String uuid = jdbc.queryForObject("SELECT public_id::text FROM places WHERE id = ?", String.class, target);
                            update(id, "{\"removePlaceIds\":[\"" + uuid + "\"]}").andExpect(status().isOk());
                        }
                        case "order" -> {
                            jdbc.queryForObject("SELECT id FROM collections WHERE id = ? FOR UPDATE", Long.class, collection);
                            jdbc.update("UPDATE collection_places SET sort_order = 99 WHERE collection_id = ? AND place_id = ?", collection, target);
                        }
                        case "delete" -> jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", collection);
                        case "pause" -> update(id, "{\"saleStatus\":\"PAUSED\"}").andExpect(status().isOk());
                        case "qualification" -> jdbc.update("UPDATE creators SET status = 'SUSPENDED' WHERE id = ?", creator);
                        case "place" -> jdbc.update("UPDATE places SET name = 'Committed place' WHERE id = ?", target);
                        default -> throw new IllegalArgumentException(change);
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                written.countDown();
                await(release);
            }));
            try {
                await(written);
                var snapshot = executor.submit(() -> versionService.createOrReuse(me, UUID.fromString(id)));
                if (change.equals("place")) {
                    assertThatThrownBy(() -> snapshot.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                            .cause().isInstanceOfSatisfying(BusinessException.class,
                                    e -> assertThat(e.getErrorCode()).isEqualTo(CollectionErrorCode.COLLECTION_SALE_CONFLICT));
                    assertThat(versionCount(id)).isZero();
                    release.countDown();
                    writer.get(10, TimeUnit.SECONDS);
                    versionService.createOrReuse(me, UUID.fromString(id));
                    assertThat(versions.findLatest(collection).orElseThrow().places().getFirst().name()).isEqualTo("Committed place");
                    return;
                }
                awaitDatabaseLock();
                release.countDown();
                writer.get(10, TimeUnit.SECONDS);
                switch (change) {
                    case "collection", "membership", "order" -> {
                        snapshot.get(10, TimeUnit.SECONDS);
                        var result = versions.findLatest(collection).orElseThrow();
                        if (change.equals("collection")) {
                            assertThat(result.title()).isEqualTo("Committed title");
                        } else if (change.equals("membership")) {
                            assertThat(result.placeCount()).isEqualTo(3);
                            assertThat(result.places()).extracting(CollectionVersionPlace::placeId).doesNotContain(target);
                        } else {
                            assertThat(result.places().getLast().placeId()).isEqualTo(target);
                        }
                    }
                    default -> {
                        var expected = switch (change) {
                            case "delete" -> CollectionErrorCode.COLLECTION_NOT_FOUND;
                            case "pause" -> CollectionErrorCode.COLLECTION_NOT_ON_SALE;
                            default -> CollectionErrorCode.CREATOR_SELLING_NOT_ALLOWED;
                        };
                        assertThatThrownBy(() -> snapshot.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                                .cause().isInstanceOfSatisfying(BusinessException.class,
                                        e -> assertThat(e.getErrorCode()).isEqualTo(expected));
                        assertThat(versionCount(id)).isZero();
                    }
                }
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedChildrenRollBackHeaderAndCommittedVersionCannotBeChanged() throws Exception {
        approve(creatorApplication());
        String id = paidAssembledCollection();
        long collection = collectionInternalId(id);
        update(id, "{\"saleStatus\":\"ON_SALE\"}").andExpect(status().isOk());
        var place = collectionQuery.findSnapshotPlaces(collection).getFirst();
        var invalid = new CollectionVersion(null, collection, 1, "incomplete", null, PinColor.GREEN, null,
                (short) 1, new byte[32], OffsetDateTime.now(), List.of(place, place));
        assertThatThrownBy(() -> transactions.executeWithoutResult(tx -> versions.insert(invalid)))
                .hasRootCauseInstanceOf(java.sql.SQLException.class);
        assertThat(versionCount(id)).isZero();

        long persisted = versionService.createOrReuse(me, UUID.fromString(id));
        var written = versions.findLatest(collection).orElseThrow();
        assertThat(written.versionNo()).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("UPDATE collection_versions SET title = 'altered' WHERE id = ?", persisted))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM collection_version_places WHERE version_id = ?", persisted))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO collection_versions(collection_id,version_no,title,place_count,pin_color,fingerprint_version,content_fingerprint)
                VALUES (?,2,'incomplete',3,'GREEN',1,?)
                """, collection, new byte[32])).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO collection_versions(collection_id,version_no,title,place_count,pin_color,fingerprint_version,content_fingerprint)
                VALUES (?,1,'duplicate',0,'GREEN',1,?)
                """, collection, new byte[32])).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        long original = written.places().getFirst().placeId();
        jdbc.update("DELETE FROM collection_places WHERE collection_id = ? AND place_id = ?", collection, original);
        jdbc.update("DELETE FROM saved_places WHERE user_id = ? AND place_id = ?", me, original);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM places WHERE id = ?", original))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(versionCount(id)).isEqualTo(1);
    }

    private String paidAssembledCollection() throws Exception {
        String id = collectionId(create(me, "{\"title\":\"draft\",\"visibility\":\"PUBLIC\",\"price\":500}"));
        for (int i = 0; i < 3; i++) {
            addPlace(id, "PUBLIC", false);
        }
        return id;
    }

    private long collectionInternalId(String id) {
        return jdbc.queryForObject("SELECT id FROM collections WHERE public_id = ?::uuid", Long.class, id);
    }

    private int versionCount(String id) {
        return jdbc.queryForObject("SELECT count(*) FROM collection_versions WHERE collection_id = ?",
                Integer.class, collectionInternalId(id));
    }

    private long creatorApplication() {
        return jdbc.queryForObject("""
                INSERT INTO creator_applications (user_id, category, intro, plan)
                VALUES (?, 'CAFE', 'Intro', 'Plan') RETURNING id
                """, Long.class, me);
    }

    private long approve(long application) {
        long admin = jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES (?, 'fixture', 'OPERATOR', 'ACTIVE') RETURNING id
                """, Long.class, randomUsername());
        fixtureAdmins.add(admin);
        jdbc.update("""
                UPDATE creator_applications SET status = 'APPROVED', reviewer_admin_id = ?, reviewed_at = now()
                 WHERE id = ?
                """, admin, application);
        long grade = jdbc.queryForObject("""
                INSERT INTO creator_grades (name, fee_rate) VALUES (?, 0.10) RETURNING id
                """, Long.class, randomUsername());
        fixtureGrades.add(grade);
        return jdbc.queryForObject("""
                INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
                VALUES (?, ?, ?, 'APPROVED', now()) RETURNING id
                """, Long.class, me, application, grade);
    }

    private long addPlace(String collection, String visibility, boolean deleted) {
        long place = jdbc.queryForObject("""
                INSERT INTO places (source_type, owner_id, name, location, category, visibility, deleted_at)
                VALUES (?, ?, 'test', ST_SetSRID(ST_MakePoint(127, 37.5), 4326)::geography, 'CAFE', ?,
                        CASE WHEN ? THEN now() ELSE NULL END) RETURNING id
                """, Long.class, visibility.equals("PUBLIC") ? "SYSTEM" : "CUSTOM",
                visibility.equals("PUBLIC") ? null : me, visibility, deleted);
        long saved = jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH') RETURNING id
                """, Long.class, me, place);
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                SELECT id, ?, ?, place_count FROM collections WHERE public_id = ?::uuid
                """, saved, place, collection);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE public_id = ?::uuid", collection);
        return place;
    }

    private boolean enabled(String collection) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT sale_enabled FROM collections WHERE public_id = ?::uuid", Boolean.class, collection));
    }

    private static String collectionId(ResultActions result) throws Exception {
        return JsonPath.read(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions update(String id, String body) throws Exception {
        return mvc.perform(put("/api/v1/collections/" + id).servletPath("/api/v1")
                .with(csrf()).with(authentication(member(me)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions create(long userId, String body) throws Exception {
        return mvc.perform(post("/api/v1/collections").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions list(long userId) throws Exception {
        return mvc.perform(get("/api/v1/collections").servletPath("/api/v1").with(authentication(member(userId))));
    }

    private static String randomUsername() {
        return "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private long insertUser(String username, String displayName) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email, display_name) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", displayName);
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long insertCollection(long ownerId, String title, String visibility, String createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, ?, ?, ?::timestamptz, ?::timestamptz) RETURNING id
                """, Long.class, ownerId, title, visibility, createdAt, createdAt);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
