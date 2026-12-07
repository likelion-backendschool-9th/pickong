package com.pickong.place.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.place.application.dto.SubmitPlaceCommand;
import com.pickong.place.application.port.in.PlaceSubmissionUseCase;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 제보 HTTP와 DB를 한 트랜잭션으로 확인합니다. PostGIS 컨테이너가 필요합니다.
 * 도메인 · 서비스 단위 테스트는 이 클래스가 아니라 Docker 없는 테스트에 있습니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlaceSubmissionIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** submit()이 보내는 좌표(37.5628, 126.9254)를 감싸는 지도 범위. /places는 bbox가 필수입니다. */
    private static final String AROUND_SUBMISSION = "126.92,37.56,126.93,37.57";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long adminId;
    private final List<Long> testUsers = new ArrayList<>();
    private final List<UUID> testPlaces = new ArrayList<>();

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    PlatformTransactionManager transactions;

    @BeforeEach
    void activeAdminFixture() {
        adminId = jdbc.queryForObject("INSERT INTO admins(username,password_hash,role,status) VALUES (?,'test-only','OPERATOR','ACTIVE') RETURNING id",
                Long.class, "place-security-" + UUID.randomUUID());
    }

    @Autowired
    TokenUseCase tokenUseCase;

    @Autowired
    PlaceSubmissionUseCase submissions;

    /** 이 클래스는 커밋합니다. 남은 제보가 있으면 다른 테스트의 회원 삭제가 외래 키에 막힙니다. */
    @AfterEach
    void deleteCommittedRows() {
        jdbc.update("DELETE FROM admins WHERE id=?", adminId);
        for (long userId : testUsers) {
            jdbc.update("DELETE FROM collections WHERE owner_id = ?", userId);
            jdbc.update("DELETE FROM saved_places WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM feeds WHERE user_id = ?", userId);
            testPlaces.addAll(jdbc.queryForList("""
                    SELECT p.public_id FROM place_submissions s JOIN places p ON p.id = s.place_id
                     WHERE s.submitter_user_id = ?
                    """, UUID.class, userId));
            jdbc.update("DELETE FROM place_submissions WHERE submitter_user_id = ?", userId);
        }
        for (UUID place : testPlaces) {
            jdbc.update("DELETE FROM places WHERE public_id = ?", place);
        }
    }

    @Test
    @DisplayName("접수 직후 공개 장소에 없고, 승인 후에만 연결된다")
    void submitThenApproveAppearsOnPublicMap() throws Exception {
        long userId = insertUser();
        Cookie member = accessCookie(userId);
        String name = uniqueName("승인");

        UUID source = insertSource(userId);
        long savedId = savePlace(userId, source);
        long mediaId = attachPersonalPhoto(userId, savedId);
        long collectionId = addToCollection(userId, savedId);
        long feed = publishSource(userId, source);
        String id = submit(member, source, name);
        assertThat(placesNamed(name)).isZero();
        mvc.perform(api(get("/api/v1/places")).param("bbox", AROUND_SUBMISSION).param("cluster", "false").cookie(member))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(name))));

        MvcResult approved = mvc.perform(api(post("/api/v1/admin/place-submissions/" + id + "/approve"))
                        .with(authentication(admin()))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.placeId").isNotEmpty())
                .andReturn();
        String placeId = JSON.readTree(approved.getResponse().getContentAsString()).get("placeId").asString();

        assertThat(placesNamed(name)).isEqualTo(1);
        String linked = jdbc.queryForObject("SELECT place_id::text FROM place_submissions WHERE id = ?", String.class, Long.valueOf(id));
        assertThat(linked).isNotBlank();
        mvc.perform(api(get("/api/v1/places")).param("bbox", AROUND_SUBMISSION).param("cluster", "false").cookie(member))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(placeId)))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(source.toString()))));
        mvc.perform(api(get("/api/v1/places")).param("bbox", AROUND_SUBMISSION).param("cluster", "false")
                        .param("system", "true").cookie(member))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(placeId)));
        assertThat(jdbc.queryForMap("SELECT source_type, visibility, owner_id FROM places WHERE public_id = ?", UUID.fromString(placeId)))
                .containsEntry("source_type", "SYSTEM").containsEntry("visibility", "PUBLIC").containsEntry("owner_id", null);
        assertThat(jdbc.queryForMap("SELECT source_type, visibility, owner_id FROM places WHERE public_id = ?", source))
                .containsEntry("source_type", "CUSTOM").containsEntry("visibility", "PRIVATE").containsEntry("owner_id", userId);
        assertThat(jdbc.queryForList("""
                SELECT p.public_id, sp.memo, sp.visit_status FROM saved_places sp JOIN places p ON p.id = sp.place_id
                 WHERE sp.user_id = ?
                """, userId)).singleElement().satisfies(saved -> assertThat(saved)
                .containsEntry("public_id", source).containsEntry("memo", "개인 메모").containsEntry("visit_status", "VISITED"));
        assertThat(jdbc.queryForObject("""
                SELECT p.public_id FROM feed_places fp JOIN places p ON p.id = fp.place_id WHERE fp.feed_id = ?
                """, UUID.class, feed)).isEqualTo(source);
        assertThat(jdbc.queryForObject("SELECT media_id FROM saved_place_photos WHERE saved_place_id = ?",
                Long.class, savedId)).isEqualTo(mediaId);
        assertThat(jdbc.queryForObject("SELECT saved_place_id FROM collection_places WHERE collection_id = ?",
                Long.class, collectionId)).isEqualTo(savedId);
        assertThat(jdbc.queryForObject("SELECT image_url FROM places WHERE public_id = ?",
                String.class, UUID.fromString(placeId))).isNull();
    }

    @Test
    @DisplayName("반려하면 사유만 남고 공개 장소는 생기지 않는다")
    void rejectDoesNotPublish() throws Exception {
        long userId = insertUser();
        Cookie member = accessCookie(userId);
        String name = uniqueName("반려");
        String id = submit(member, insertSource(userId), name);

        mvc.perform(api(post("/api/v1/admin/place-submissions/" + id + "/reject"))
                        .with(authentication(admin()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"위치가 불명확합니다\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("위치가 불명확합니다"))
                .andExpect(jsonPath("$.placeId").value(nullValue()));

        assertThat(placesNamed(name)).isZero();
        assertThat(jdbc.queryForObject("SELECT place_id FROM place_submissions WHERE id = ?", Long.class, Long.valueOf(id))).isNull();
    }

    @Test
    @DisplayName("없는 제보는 404, 빈 반려 사유와 원본 ID 없음은 400, 재승인은 409")
    void httpErrors() throws Exception {
        long userId = insertUser();
        Cookie member = accessCookie(userId);

        mvc.perform(api(get("/api/v1/admin/place-submissions/999999999")).with(authentication(admin())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_SUBMISSION_NOT_FOUND"));

        mvc.perform(api(post("/api/v1/place-submissions"))
                        .with(csrf())
                        .cookie(member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"좌표없음\",\"category\":\"SHOP\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        String id = submit(member, insertSource(userId), uniqueName("재처리"));
        mvc.perform(api(post("/api/v1/admin/place-submissions/" + id + "/reject"))
                        .with(authentication(admin()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REJECT_REASON_REQUIRED"));

        mvc.perform(api(post("/api/v1/admin/place-submissions/" + id + "/approve"))
                        .with(authentication(admin()))
                        .with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(api(post("/api/v1/admin/place-submissions/" + id + "/approve"))
                        .with(authentication(admin()))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"));
    }

    @Test
    @DisplayName("같은 제보를 동시에 승인하면 공개 장소는 하나만 남는다")
    void concurrentApproveRollsBackTheLoser() throws Exception {
        long userId = insertUser();
        String name = uniqueName("동시승인");
        long id = submissions.submit(command(userId, name)).submission().getId();

        List<Object> outcomes = race(
                () -> submissions.approve(id, 7L),
                () -> submissions.approve(id, 8L));

        assertThat(successCount(outcomes)).isEqualTo(1);
        assertThat(conflictCount(outcomes)).isEqualTo(1);
        assertThat(placesNamed(name)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM place_submissions WHERE id = ?", String.class, id)).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("같은 제보를 동시에 승인과 반려하면 한 결과만 남는다")
    void concurrentApproveAndReject() throws Exception {
        long userId = insertUser();
        String name = uniqueName("동시분기");
        long id = submissions.submit(command(userId, name)).submission().getId();

        List<Object> outcomes = race(
                () -> submissions.approve(id, 7L),
                () -> submissions.reject(id, 8L, "위치가 불명확합니다"));

        assertThat(successCount(outcomes)).isEqualTo(1);
        assertThat(conflictCount(outcomes)).isEqualTo(1);
        String status = jdbc.queryForObject("SELECT status FROM place_submissions WHERE id = ?", String.class, id);
        if ("APPROVED".equals(status)) {
            assertThat(placesNamed(name)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT place_id FROM place_submissions WHERE id = ?", Long.class, id)).isNotNull();
        } else {
            assertThat(status).isEqualTo("REJECTED");
            assertThat(placesNamed(name)).isZero();
            assertThat(jdbc.queryForObject("SELECT place_id FROM place_submissions WHERE id = ?", Long.class, id)).isNull();
        }
    }

    @Test
    @DisplayName("공개 장소 저장이 실패하면 제보는 대기 상태로 남는다")
    void placeSaveFailureRollsBack() {
        long userId = insertUser();
        String name = uniqueName("롤백");
        long id = submissions.submit(command(userId, name)).submission().getId();
        jdbc.execute("ALTER TABLE places ADD CONSTRAINT ck_places_step12_fail CHECK (name <> '" + name + "')");
        try {
            assertThatThrownBy(() -> submissions.approve(id, 7L)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("ALTER TABLE places DROP CONSTRAINT IF EXISTS ck_places_step12_fail");
        }
        assertThat(jdbc.queryForObject("SELECT status FROM place_submissions WHERE id = ?", String.class, id)).isEqualTo("PENDING");
        assertThat(placesNamed(name)).isZero();
    }

    @Test
    void onlyOwnedActivePrivateCustomSourcesCanBeSubmitted() throws Exception {
        long owner = insertUser();
        long other = insertUser();
        Cookie member = accessCookie(owner);
        UUID otherSource = insertSource(other);
        UUID deleted = insertSource(owner);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE public_id = ?", deleted);
        publishSource(other, otherSource);
        mvc.perform(api(get("/api/v1/places/" + otherSource)).cookie(member)).andExpect(status().isOk());
        savePlace(owner, otherSource);

        for (UUID source : List.of(otherSource, deleted, UUID.randomUUID(), insertPlace("SYSTEM", "PUBLIC", null),
                insertPlace("CUSTOM", "PRIVATE", null), insertPlace("CUSTOM", "PUBLIC", owner))) {
            expectError(submitRequest(source, Map.of("ownerId", owner, "submitterUserId", other))
                    .cookie(member).with(csrf()), 404, "PLACE_NOT_FOUND");
        }
        expectError(submitRequest(insertSource(owner), Map.of()).with(csrf()), 401, "UNAUTHORIZED");
        expectError(submitRequest(insertSource(owner), Map.of()).cookie(member), 403, "INVALID_CSRF_TOKEN");
    }

    @Test
    void validatesRequestAndTakesLocationAndIdentityFromTheServer() throws Exception {
        long owner = insertUser();
        long other = insertUser();
        Cookie member = accessCookie(owner);
        UUID source = insertSource(owner);
        expectError(submitRequest("1-1-1-1-1", Map.of()).cookie(member).with(csrf()), 400, "INVALID_INPUT");
        expectError(api(post("/api/v1/place-submissions")).cookie(member).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"옛 제보\",\"lat\":37,\"lng\":127,\"category\":\"SHOP\"}"), 400, "INVALID_INPUT");
        expectError(submitRequest(source, Map.of("name", " ")).cookie(member).with(csrf()), 400, "SUBMISSION_NAME_REQUIRED");
        expectError(submitRequest(source, Map.of("name", "😀".repeat(41))).cookie(member).with(csrf()), 400, "NAME_TOO_LONG");
        expectError(submitRequest(source, Map.of("description", "😀".repeat(201))).cookie(member).with(csrf()), 400, "DESCRIPTION_TOO_LONG");
        expectError(submitRequest(source, Map.of("category", " ")).cookie(member).with(csrf()), 400, "CATEGORY_REQUIRED");
        expectError(submitRequest(source, Map.of("category", "UNKNOWN")).cookie(member).with(csrf()), 400, "INVALID_CATEGORY");

        String name = "😀".repeat(40);
        String description = "😀".repeat(200);
        String submitter = jdbc.queryForObject("SELECT public_id::text FROM users WHERE id = ?", String.class, owner);
        var result = mvc.perform(submitRequest(source, Map.of(
                        "name", "  " + name + "  ", "description", " " + description + " ", "category", " SHOP ",
                        "address", "다른 주소", "lat", 80, "lng", 5, "userId", other, "ownerId", other, "imageUrl", "blob:private"))
                        .cookie(member).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.category").value("SHOP"))
                .andExpect(jsonPath("$.address").value("원본 주소"))
                .andExpect(jsonPath("$.lat").value(37.5628))
                .andExpect(jsonPath("$.lng").value(126.9254))
                .andExpect(jsonPath("$.submitter.id").value(submitter))
                .andExpect(jsonPath("$.imageUrl").value(nullValue()))
                .andExpect(jsonPath("$.reviewedAt").value(nullValue()))
                .andExpect(jsonPath("$.rejectReason").value(nullValue()))
                .andExpect(jsonPath("$.sourcePlacePublicId").doesNotExist())
                .andReturn();
        long id = Long.parseLong(JSON.readTree(result.getResponse().getContentAsString()).get("id").asString());
        assertThat(submissions.get(id).submission().getSourcePlacePublicId()).isEqualTo(source);
        mvc.perform(submitRequest(insertSource(owner), Map.of("description", "  ")).cookie(member).with(csrf()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.description").value(nullValue()));
    }

    @Test
    void eligibilityAndRetriesFollowReviewStatus() throws Exception {
        long owner = insertUser();
        long other = insertUser();
        Cookie member = accessCookie(owner);
        UUID source = insertSource(owner);
        UUID otherSource = insertSource(other);
        UUID system = insertPlace("SYSTEM", "PUBLIC", null);
        publishSource(other, otherSource);
        for (UUID saved : List.of(source, otherSource, system)) {
            savePlace(owner, saved);
        }
        assertEligibility(member, source, true, null);
        // 남의 장소는 제보가 승인됐어도 상태를 보여 주지 않습니다 (#519)
        assertEligibility(member, otherSource, false, null);
        assertEligibility(member, system, false, null);
        String rejected = submit(member, source, uniqueName("반려"));
        assertEligibility(member, source, false, "PENDING");
        assertRejectReason(member, source, null);
        expectError(submitRequest(source, Map.of()).cookie(member).with(csrf()), 409, "PLACE_SUBMISSION_ALREADY_EXISTS");
        submissions.reject(Long.parseLong(rejected), adminId, "사유");
        assertEligibility(member, source, true, "REJECTED");
        assertRejectReason(member, source, "사유");
        String approved = submit(member, source, uniqueName("재제보"));
        submissions.approve(Long.parseLong(approved), adminId);
        expectError(submitRequest(source, Map.of()).cookie(member).with(csrf()), 409, "PLACE_SUBMISSION_ALREADY_EXISTS");
        assertEligibility(member, source, false, "APPROVED");
        // 다시 제보해 승인되면 지난 반려 사유는 보이지 않습니다
        assertRejectReason(member, source, null);
        assertThat(jdbc.queryForList("SELECT status FROM place_submissions WHERE source_place_public_id = ? ORDER BY id",
                String.class, source)).containsExactly("REJECTED", "APPROVED");
    }

    @Test
    void concurrentHttpSubmissionsCreateExactlyOneActiveRow() throws Exception {
        long owner = insertUser();
        Cookie member = accessCookie(owner);
        UUID source = insertSource(owner);
        var statuses = new ConcurrentLinkedQueue<Integer>();
        Runnable request = () -> {
            try {
                var response = mvc.perform(submitRequest(source, Map.of()).cookie(member).with(csrf())).andReturn().getResponse();
                if (response.getStatus() == 409) {
                    assertThat(JSON.readTree(response.getContentAsString()).get("code").asString())
                            .isEqualTo("PLACE_SUBMISSION_ALREADY_EXISTS");
                }
                statuses.add(response.getStatus());
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        };
        assertThat(race(request, request)).containsExactly("ok", "ok");
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_submissions WHERE source_place_public_id = ?",
                Integer.class, source)).isEqualTo(1);
    }

    @Test
    void snapshotsAndReviewSurvivePhysicalDeletionAndAnonymization() throws Exception {
        long owner = insertUser();
        UUID source = insertSource(owner);
        String id = submit(accessCookie(owner), source, "접수 당시 이름");
        jdbc.update("UPDATE places SET address = '바뀐 주소', name = '바뀐 이름' WHERE public_id = ?", source);
        jdbc.update("DELETE FROM places WHERE public_id = ?", source);
        String username = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, owner);
        jdbc.update("""
                UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days'
                 WHERE id = ?
                """, owner);
        assertThat(withdrawals.anonymize(owner)).isTrue();

        mvc.perform(api(get("/api/v1/admin/place-submissions/" + id)).with(authentication(admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.address").value("원본 주소"))
                .andExpect(jsonPath("$.name").value("접수 당시 이름"))
                .andExpect(jsonPath("$.submitter.username").value(org.hamcrest.Matchers.not(username)));
        assertThat(submissions.get(Long.parseLong(id)).submission().getSourcePlacePublicId()).isEqualTo(source);
        assertThat(submissions.approve(Long.parseLong(id), adminId).submission().getStatus().name()).isEqualTo("APPROVED");
    }

    @Test
    void sourceDeletionAndUpdateHoldingTheRowLockAreObservedAtIntake() throws Exception {
        long owner = insertUser();
        UUID updating = insertSource(owner);
        UUID deleting = insertSource(owner);
        assertThat(submitDuringSourceMutation(owner, updating,
                () -> jdbc.update("UPDATE places SET address = '바뀐 주소' WHERE public_id = ?", updating)))
                .isEqualTo("바뀐 주소");
        assertThat(submitDuringSourceMutation(owner, deleting,
                () -> jdbc.update("DELETE FROM places WHERE public_id = ?", deleting)))
                .isEqualTo("PLACE_NOT_FOUND");
    }

    private String submitDuringSourceMutation(long owner, UUID source, Runnable mutate) throws Exception {
        var worker = Executors.newSingleThreadExecutor();
        try {
            Future<String> intake = new TransactionTemplate(transactions).execute(status -> {
                mutate.run();
                Future<String> pending = worker.submit(() -> {
                    try {
                        return submissions.submit(new SubmitPlaceCommand(owner, source, "경합 제보", "SHOP", null))
                                .submission().getAddress();
                    } catch (BusinessException exception) {
                        return ((PlaceErrorCode) exception.getErrorCode()).name();
                    }
                });
                assertThat(awaitSourceLock()).as("접수가 원본 행 잠금을 기다림").isTrue();
                return pending;
            });
            return intake.get(10, TimeUnit.SECONDS);
        } finally {
            worker.shutdownNow();
        }
    }

    private boolean awaitSourceLock() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            // pg_stat_activity는 트랜잭션에서 스냅샷을 캐시하므로 매번 지웁니다.
            jdbc.execute("SELECT pg_stat_clear_snapshot()");
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                     WHERE wait_event_type = 'Lock' AND pg_backend_pid() = ANY(pg_blocking_pids(pid))
                       AND query LIKE '%FOR SHARE%')
                    """, Boolean.class))) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
        }
        return false;
    }

    @Test
    void legacyPendingCanBeReviewedAndPastApprovalStaysCustom() throws Exception {
        long user = insertUser();
        long pending = insertLegacySubmission(user, "예전 대기");
        long reviewed = insertLegacySubmission(user, "예전 승인");
        UUID oldPublicPlace = insertPlace("CUSTOM", "PUBLIC", null);
        jdbc.update("""
                UPDATE place_submissions SET status = 'APPROVED', reviewer_admin_id = ?, reviewed_at = now(),
                    place_id = (SELECT id FROM places WHERE public_id = ?) WHERE id = ?
                """, adminId, oldPublicPlace, reviewed);

        mvc.perform(api(get("/api/v1/admin/place-submissions")).with(authentication(admin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + pending + "')].imageUrl").value(org.hamcrest.Matchers.hasItem("/legacy.jpg")));
        assertThat(submissions.get(pending).submission().getSourcePlacePublicId()).isNull();
        var approved = submissions.approve(pending, adminId);
        assertThat(jdbc.queryForMap("SELECT source_type, image_url FROM places WHERE public_id = ?", approved.placePublicId()))
                .containsEntry("source_type", "SYSTEM").containsEntry("image_url", "/legacy.jpg");
        assertThat(jdbc.queryForObject("SELECT source_type FROM places WHERE public_id = ?", String.class, oldPublicPlace))
                .isEqualTo("CUSTOM");
        assertThat(submissions.get(reviewed).placePublicId()).isEqualTo(oldPublicPlace);
    }

    private long insertLegacySubmission(long user, String name) {
        return jdbc.queryForObject("""
                INSERT INTO place_submissions (submitter_user_id, name, category, image_url, location)
                VALUES (?, ?, 'SHOP', '/legacy.jpg', ST_GeogFromText('SRID=4326;POINT(126.9254 37.5628)'))
                RETURNING id
                """, Long.class, user, name);
    }

    private static MockHttpServletRequestBuilder submitRequest(Object source, Map<String, Object> fields) {
        var payload = JSON.createObjectNode();
        payload.put("sourcePlaceId", source.toString()).put("name", "제보 이름").put("category", "SHOP");
        fields.forEach((key, value) -> payload.set(key, JSON.valueToTree(value)));
        return api(post("/api/v1/place-submissions")).contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    private void expectError(MockHttpServletRequestBuilder request, int httpStatus, String code) throws Exception {
        mvc.perform(request).andExpect(status().is(httpStatus))
                .andExpect(jsonPath("$.status").value(httpStatus)).andExpect(jsonPath("$.code").value(code));
    }

    /** submissionStatus: 가장 최근 제보의 상태. null이면 응답에 필드가 없어야 합니다 */
    private void assertEligibility(Cookie member, UUID place, boolean eligible, String submissionStatus) throws Exception {
        ResultActions result = mvc.perform(api(get("/api/v1/saved-places")).cookie(member)).andExpect(status().isOk());
        String row = "$[?(@.place.id == '" + place + "')]";
        result.andExpect(jsonPath(row + ".canSubmitPlace").value(org.hamcrest.Matchers.contains(eligible)))
                .andExpect(jsonPath(row + ".memo").value(org.hamcrest.Matchers.contains("개인 메모")))
                .andExpect(jsonPath(row + ".place.ownerId").doesNotHaveJsonPath())
                .andExpect(submissionStatus == null
                        ? jsonPath(row + ".submissionStatus").doesNotHaveJsonPath()
                        : jsonPath(row + ".submissionStatus").value(org.hamcrest.Matchers.contains(submissionStatus)));
    }

    /** reason이 null이면 응답에 submissionRejectReason이 없어야 합니다 */
    private void assertRejectReason(Cookie member, UUID place, String reason) throws Exception {
        String path = "$[?(@.place.id == '" + place + "')].submissionRejectReason";
        mvc.perform(api(get("/api/v1/saved-places")).cookie(member)).andExpect(status().isOk())
                .andExpect(reason == null
                        ? jsonPath(path).doesNotHaveJsonPath()
                        : jsonPath(path).value(org.hamcrest.Matchers.contains(reason)));
    }

    private long savePlace(long userId, UUID place) {
        return jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, visit_status, memo, source_type)
                SELECT ?, id, 'VISITED', '개인 메모', 'SEARCH' FROM places WHERE public_id = ?
                RETURNING id
                """, Long.class, userId, place);
    }

    private long attachPersonalPhoto(long userId, long savedPlace) {
        long mediaId = jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, mime_type, size_bytes, purpose)
                VALUES (?, 'UPLOADED', ?, 'image/webp', 10, 'SAVED_PLACE') RETURNING id
                """, Long.class, userId, "saved-places/" + UUID.randomUUID() + ".webp");
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", savedPlace, mediaId);
        return mediaId;
    }

    private long addToCollection(long userId, long savedPlace) {
        long collectionId = jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility) VALUES (?, '개인 컬렉션', 'PRIVATE') RETURNING id
                """, Long.class, userId);
        jdbc.update("""
                INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
                SELECT ?, id, place_id, 0 FROM saved_places WHERE id = ?
                """, collectionId, savedPlace);
        return collectionId;
    }

    private long publishSource(long userId, UUID place) {
        long feed = jdbc.queryForObject("""
                INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id
                """, Long.class, userId);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) SELECT ?, id FROM places WHERE public_id = ?", feed, place);
        return feed;
    }

    private String submit(Cookie member, UUID sourceId, String name) throws Exception {
        MvcResult result = mvc.perform(api(post("/api/v1/place-submissions"))
                        .with(csrf())
                        .cookie(member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourcePlaceId":"%s","name":"%s","description":"설명","category":"SHOP"}
                                """.formatted(sourceId, name)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.placeId").value(nullValue()))
                .andReturn();
        JsonNode body = JSON.readTree(result.getResponse().getContentAsString());
        return body.get("id").asString();
    }

    private List<Object> race(Runnable first, Runnable second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> left = pool.submit(() -> runRace(ready, start, first));
            Future<Object> right = pool.submit(() -> runRace(ready, start, second));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Object> outcomes = new ArrayList<>();
            outcomes.add(left.get(10, TimeUnit.SECONDS));
            outcomes.add(right.get(10, TimeUnit.SECONDS));
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private Object runRace(CountDownLatch ready, CountDownLatch start, Runnable action) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                return new IllegalStateException("동시 실행을 시작하지 못했습니다.");
            }
            action.run();
            return "ok";
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return exception;
        } catch (RuntimeException exception) {
            return exception;
        }
    }

    private static long successCount(List<Object> outcomes) {
        return outcomes.stream().filter("ok"::equals).count();
    }

    private static long conflictCount(List<Object> outcomes) {
        return outcomes.stream()
                .filter(BusinessException.class::isInstance)
                .map(BusinessException.class::cast)
                .filter(exception -> exception.getErrorCode() == PlaceErrorCode.ALREADY_REVIEWED)
                .count();
    }

    private long insertUser() {
        String username = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long userId = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, username);
        testUsers.add(userId);
        return userId;
    }

    private Cookie accessCookie(long userId) {
        return new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(userId).accessToken());
    }

    private int placesNamed(String name) {
        return jdbc.queryForObject("SELECT count(*) FROM places WHERE name = ?", Integer.class, name);
    }

    private SubmitPlaceCommand command(long userId, String name) {
        return new SubmitPlaceCommand(userId, insertSource(userId), name, "SHOP", "설명");
    }

    private UUID insertSource(long ownerId) {
        return insertPlace("CUSTOM", "PRIVATE", ownerId);
    }

    private UUID insertPlace(String type, String visibility, Long ownerId) {
        UUID place = jdbc.queryForObject("""
                INSERT INTO places (source_type, visibility, owner_id, name, address, category, location)
                VALUES (?, ?, ?, '원본 장소', '원본 주소', 'SHOP',
                        ST_SetSRID(ST_MakePoint(126.9254, 37.5628), 4326)::geography)
                RETURNING public_id
                """, UUID.class, type, visibility, ownerId);
        testPlaces.add(place);
        return place;
    }

    private static String uniqueName(String label) {
        return label + UUID.randomUUID().toString().substring(0, 8);
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1");
    }

    private UsernamePasswordAuthenticationToken admin() {
        return UsernamePasswordAuthenticationToken.authenticated(
                new AdminPrincipal(adminId), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
}
