package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class CreatorApplicationSchemaMigrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private static final String LATEST_DEV_VERSION = "50";
    private static final String CREATOR_VERSION = "51";
    private static final long MISSING_ID = Long.MAX_VALUE;
    private static final OffsetDateTime SUBMITTED_AT = OffsetDateTime.parse("2026-12-01T00:00:00Z");
    private static final OffsetDateTime REVIEWED_AT = SUBMITTED_AT.plusHours(1);
    private static final OffsetDateTime REDACTED_AT = REVIEWED_AT.plusDays(1);

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void createIsolatedDatabase() {
        var containerDataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        String database = "creator_review_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(containerDataSource).execute("CREATE DATABASE " + database + " TEMPLATE template0");
        String jdbcUrl = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database);
        dataSource = new DriverManagerDataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void migratesEmptyDatabaseAndCreatesTheReviewSchemaWithoutSeeds() {
        var flyway = migrate();

        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo(CREATOR_VERSION);
        assertThat(jdbc.queryForList("""
                SELECT script FROM flyway_schema_history
                WHERE version IN ('39', '40', '42', ?, ?) AND success ORDER BY installed_rank
                """, String.class, LATEST_DEV_VERSION, CREATOR_VERSION)).containsExactly(
                        "V39__recount_feed_count_without_private.sql",
                        "V40__create_message_hidden_users.sql",
                        "V42__add_feed_list_cursor_indexes.sql",
                        "V50__add_user_settings_map_scope.sql",
                        "V51__create_creator_application_tables.sql");
        assertThat(jdbc.queryForList("SELECT extname FROM pg_extension", String.class)).contains("postgis");
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name LIKE 'creator%'
                """, String.class)).containsExactlyInAnyOrder(
                "creator_grades", "creator_applications", "creators", "creator_status_histories");
        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'creator_applications'
                """, String.class)).containsExactlyInAnyOrder("id", "public_id", "user_id", "category", "intro",
                "plan", "channel_url", "status", "submitted_at", "reviewer_admin_id", "reviewed_at", "rejection_reason",
                "redacted_at");
        assertThat(jdbc.queryForMap("""
                SELECT data_type, numeric_precision, numeric_scale, is_nullable
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'creator_grades' AND column_name = 'fee_rate'
                """)).containsEntry("data_type", "numeric").containsEntry("numeric_precision", 5)
                .containsEntry("numeric_scale", 2).containsEntry("is_nullable", "NO");
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.table_constraints
                WHERE table_schema = 'public' AND constraint_type = 'PRIMARY KEY' AND table_name LIKE 'creator%'
                """, String.class)).containsExactlyInAnyOrder(
                "creator_grades", "creator_applications", "creators", "creator_status_histories");
        assertThat(jdbc.queryForList("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'creator_applications'
                """, String.class)).anySatisfy(index -> assertThat(index)
                        .contains("UNIQUE", "ux_creator_applications_pending_user", "(user_id)", "WHERE", "PENDING"))
                .anySatisfy(index -> assertThat(index)
                        .contains("ix_creator_applications_user_history", "(user_id, submitted_at DESC, id DESC)"))
                .anySatisfy(index -> assertThat(index)
                        .contains("ix_creator_applications_pending ", "(submitted_at DESC, id DESC)", "WHERE", "PENDING"))
                .anySatisfy(index -> assertThat(index)
                        .contains("ix_creator_applications_reviewed", "(submitted_at DESC, id DESC)", "APPROVED", "REJECTED"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM creator_grades", Long.class)).isZero();
    }

    @Test
    void upgradesLatestDevAndPreservesExistingDataReferencesAndChecksumsWhenRepeated() {
        var base = flyway().target(LATEST_DEV_VERSION).load();
        base.migrate();
        base.validate();
        assertThat(base.info().current().getVersion().getVersion()).isEqualTo(LATEST_DEV_VERSION);
        assertThat(jdbc.queryForObject("SELECT to_regclass('public.creator_applications') IS NULL", Boolean.class)).isTrue();
        long user = user("upgrade_member");
        long bannedUser = insertId("INSERT INTO users (username, status) VALUES ('upgrade_banned', 'BANNED') RETURNING id");
        long admin = admin();
        long audit = insertId("""
                INSERT INTO admin_action_logs (admin_id, action_type, target_type, target_id, reason)
                VALUES (?, 'SANCTION_USER', 'USER', ?, 'existing audit') RETURNING id
                """, admin, user);
        long sanction = insertId("""
                INSERT INTO user_sanctions (user_id, type, reason, admin_id)
                VALUES (?, 'BAN', 'existing sanction', ?) RETURNING id
                """, bannedUser, admin);
        long publicFeed = insertId("INSERT INTO feeds (user_id, visibility) VALUES (?, 'PUBLIC') RETURNING id", user);
        long privateFeed = insertId("INSERT INTO feeds (user_id, visibility) VALUES (?, 'PRIVATE') RETURNING id", user);
        jdbc.update("UPDATE users SET feed_count = 1 WHERE id = ?", user);
        long place = insertId("""
                INSERT INTO places (name, address, category, source_type, location)
                VALUES ('Existing place', 'Fixture address', 'CAFE', 'SYSTEM',
                        ST_SetSRID(ST_MakePoint(126.978, 37.5665), 4326)::geography)
                RETURNING id
                """);
        long savedPlace = insertId("""
                INSERT INTO saved_places (user_id, place_id, source_type, source_feed_id)
                VALUES (?, ?, 'FEED', ?) RETURNING id
                """, user, place, publicFeed);
        long conversation = insertId("""
                INSERT INTO conversations (type, direct_key, created_by)
                VALUES ('DIRECT', ?, ?) RETURNING id
                """, user + ":" + bannedUser, user);
        long message = insertId("""
                INSERT INTO messages (conversation_id, sender_id, client_message_id, content)
                VALUES (?, ?, ?, 'Existing message') RETURNING id
                """, conversation, user, UUID.randomUUID());
        jdbc.update("INSERT INTO message_hidden_users (message_id, user_id) VALUES (?, ?)", message, bannedUser);
        var beforeUser = row("users", user);
        var beforeBannedUser = row("users", bannedUser);
        var beforeAdmin = row("admins", admin);
        var beforeAudit = row("admin_action_logs", audit);
        var beforeSanction = row("user_sanctions", sanction);
        var beforePublicFeed = row("feeds", publicFeed);
        var beforePrivateFeed = row("feeds", privateFeed);
        var beforePlace = row("places", place);
        var beforeSavedPlace = row("saved_places", savedPlace);
        var beforeConversation = row("conversations", conversation);
        var beforeMessage = row("messages", message);
        var beforeChecksums = jdbc.queryForList("""
                SELECT version, checksum FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank
                """);
        var beforeConstraints = existingConstraints();
        var beforeIndexes = existingDevIndexes();
        assertThat(beforeIndexes).hasSize(3);

        // 크리에이터 마이그레이션까지만 올림. 뒤에 다른 마이그레이션(V52 컬렉션 ERD 맞추기 등)이 생겨도 이 검증이 깨지지 않게
        var flyway = flyway().target(CREATOR_VERSION).load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
        flyway.validate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo(CREATOR_VERSION);
        assertThat(row("users", user)).isEqualTo(beforeUser);
        assertThat(row("users", bannedUser)).isEqualTo(beforeBannedUser);
        assertThat(row("admins", admin)).isEqualTo(beforeAdmin);
        assertThat(row("admin_action_logs", audit)).isEqualTo(beforeAudit);
        assertThat(row("user_sanctions", sanction)).isEqualTo(beforeSanction);
        assertThat(row("feeds", publicFeed)).isEqualTo(beforePublicFeed);
        assertThat(row("feeds", privateFeed)).isEqualTo(beforePrivateFeed);
        assertThat(row("places", place)).isEqualTo(beforePlace);
        assertThat(row("saved_places", savedPlace)).isEqualTo(beforeSavedPlace);
        assertThat(row("conversations", conversation)).isEqualTo(beforeConversation);
        assertThat(row("messages", message)).isEqualTo(beforeMessage);
        assertThat(jdbc.queryForList("SELECT user_id FROM message_hidden_users WHERE message_id = ?", Long.class, message))
                .containsExactly(bannedUser);
        assertThat(jdbc.queryForList("""
                SELECT version, checksum FROM flyway_schema_history
                WHERE version IS NOT NULL AND version <> ? ORDER BY installed_rank
                """, CREATOR_VERSION)).isEqualTo(beforeChecksums);
        assertThat(existingConstraints()).isEqualTo(beforeConstraints);
        assertThat(existingDevIndexes()).isEqualTo(beforeIndexes);
    }

    private List<Map<String, Object>> existingConstraints() {
        return jdbc.queryForList("""
                SELECT conrelid::regclass::text AS table_name, conname, pg_get_constraintdef(oid) AS definition
                FROM pg_constraint
                WHERE conrelid IN ('users'::regclass, 'admins'::regclass, 'admin_action_logs'::regclass,
                                 'user_sanctions'::regclass, 'feeds'::regclass, 'places'::regclass, 'saved_places'::regclass,
                                 'conversations'::regclass, 'messages'::regclass, 'message_hidden_users'::regclass)
                ORDER BY table_name, conname
                """);
    }

    private List<String> existingDevIndexes() {
        return jdbc.queryForList("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = 'public'
                AND indexname IN ('ix_message_hidden_users_user_id', 'idx_feeds_list_created', 'idx_feeds_list_user_created')
                ORDER BY indexname
                """, String.class);
    }

    @Test
    void permitsOnePendingApplicationPerMemberAndEnforcesPublicIdsAndUserReferences() {
        migrate();
        long member = user("pending_member");
        long another = user("another_member");
        UUID firstPublicId = UUID.randomUUID();
        long first = application(member, firstPublicId);
        long second = insertId("""
                INSERT INTO creator_applications (user_id, category, intro, plan)
                VALUES (?, 'CULTURE', 'Introduction', 'Plan') RETURNING id
                """, another);

        assertThat(row("creator_applications", first)).containsEntry("status", "PENDING")
                .containsEntry("public_id", firstPublicId);
        assertThat(row("creator_applications", second)).containsEntry("status", "PENDING")
                .extractingByKey("public_id").isInstanceOf(UUID.class).isNotEqualTo(firstPublicId);
        assertConstraint("23505", "ux_creator_applications_pending_user", () -> application(member, UUID.randomUUID()));
        assertConstraint("23505", "uk_creator_applications_public_id", () -> application(user("uuid_member"), firstPublicId));
        assertConstraint("23503", "fk_creator_applications_user", () -> application(MISSING_ID, UUID.randomUUID()));
    }

    @Test
    void enforcesReviewFieldsStateAndTimestamps() {
        migrate();
        long application = application(user("review_member"), UUID.randomUUID());
        long admin = admin();

        for (String status : new String[]{"NONE", "REVIEWED", "SUSPENDED"}) {
            assertConstraint("23514", "ck_creator_applications_status",
                    () -> review(application, status, admin, REVIEWED_AT, null));
        }
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "PENDING", admin, null, null));
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "PENDING", null, REVIEWED_AT, null));
        assertConstraint("23514", "ck_creator_applications_reason_presence",
                () -> review(application, "PENDING", null, null, "reason"));
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "APPROVED", null, REVIEWED_AT, null));
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "APPROVED", admin, null, null));
        assertConstraint("23514", "ck_creator_applications_reason_presence",
                () -> review(application, "APPROVED", admin, REVIEWED_AT, "reason"));
        assertConstraint("23503", "fk_creator_applications_reviewer",
                () -> review(application, "APPROVED", MISSING_ID, REVIEWED_AT, null));
        assertConstraint("23514", "ck_creator_applications_review_time",
                () -> review(application, "APPROVED", admin, SUBMITTED_AT.minusSeconds(1), null));

        review(application, "APPROVED", admin, SUBMITTED_AT, null);
        assertThat(row("creator_applications", application)).containsEntry("status", "APPROVED")
                .containsEntry("reviewer_admin_id", admin);
    }

    @Test
    void acceptsTwoHundredCodePointsAndKeepsRejectedRoundsWhenReapplying() {
        migrate();
        long member = user("reapply_member");
        long admin = admin();
        UUID publicId = UUID.randomUUID();
        long application = application(member, publicId);

        assertConstraint("23514", "ck_creator_applications_reason_presence",
                () -> review(application, "REJECTED", admin, REVIEWED_AT, null));
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "REJECTED", null, REVIEWED_AT, "reason"));
        assertConstraint("23514", "ck_creator_applications_review_fields",
                () -> review(application, "REJECTED", admin, null, "reason"));
        for (String invalid : new String[]{"", " \t\u00a0\u3000", "🙂".repeat(201)}) {
            assertConstraint("23514", "ck_creator_applications_reason_text",
                    () -> review(application, "REJECTED", admin, REVIEWED_AT, invalid));
        }
        String reason = "🙂".repeat(200);
        review(application, "REJECTED", admin, REVIEWED_AT, reason);
        var rejected = row("creator_applications", application);
        UUID nextPublicId = UUID.randomUUID();
        long next = application(member, nextPublicId);

        assertThat(next).isNotEqualTo(application);
        assertThat(row("creator_applications", next)).containsEntry("status", "PENDING")
                .containsEntry("public_id", nextPublicId);
        assertThat(row("creator_applications", application)).isEqualTo(rejected)
                .containsEntry("rejection_reason", reason).containsEntry("public_id", publicId);
    }

    @Test
    void enforcesQualificationGradeHistoryAndRestrictiveReferences() {
        migrate();
        long member = user("qualified_member");
        long another = user("other_creator");
        long admin = admin();
        long application = application(member, UUID.randomUUID());
        review(application, "APPROVED", admin, REVIEWED_AT, null);

        assertConstraint("23503", "fk_creators_approved_application", () -> creator(member, MISSING_ID, null));
        assertConstraint("23503", "fk_creators_approved_application", () -> creator(another, application, null));
        assertConstraint("23503", "fk_creators_grade", () -> creator(member, application, MISSING_ID));
        long creator = creator(member, application, null);
        assertThat(row("creators", creator)).containsEntry("grade_id", null);
        assertConstraint("23505", "uk_creators_user", () -> creator(member, application, null));
        assertConstraint("23503", "fk_creators_approved_application",
                () -> jdbc.update("DELETE FROM creator_applications WHERE id = ?", application));
        assertConstraint("23514", "ck_creators_status",
                () -> jdbc.update("UPDATE creators SET status = 'PENDING' WHERE id = ?", creator));

        long grade = grade("Fixture grade", "0.30");
        assertThat(jdbc.update("UPDATE creators SET grade_id = ? WHERE id = ?", grade, creator)).isEqualTo(1);
        assertConstraint("23503", "fk_creator_status_histories_creator", () -> history(MISSING_ID, admin, application));
        assertConstraint("23503", "fk_creator_status_histories_admin", () -> history(creator, MISSING_ID, application));
        assertConstraint("23503", "fk_creator_status_histories_application", () -> history(creator, admin, MISSING_ID));
        long history = history(creator, admin, application);
        assertConstraint("23514", "ck_creator_status_histories_status",
                () -> jdbc.update("UPDATE creator_status_histories SET status = 'REJECTED' WHERE id = ?", history));

        long pending = application(user("referenced_member"), UUID.randomUUID());
        assertConstraint("23503", "fk_creator_applications_user",
                () -> jdbc.update("DELETE FROM users WHERE id = ?", row("creator_applications", pending).get("user_id")));
        assertConstraint("23503", "fk_creator_applications_reviewer",
                () -> jdbc.update("DELETE FROM admins WHERE id = ?", admin));
        long historyAdmin = insertId("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES ('history_operator', 'fixture-hash', 'OPERATOR', 'ACTIVE') RETURNING id
                """);
        history(creator, historyAdmin, null);
        assertConstraint("23503", "fk_creator_status_histories_admin",
                () -> jdbc.update("DELETE FROM admins WHERE id = ?", historyAdmin));
        assertConstraint("23503", "fk_creator_status_histories_creator",
                () -> jdbc.update("DELETE FROM creators WHERE id = ?", creator));
        assertConstraint("23503", "fk_creators_grade", () -> jdbc.update("DELETE FROM creator_grades WHERE id = ?", grade));
    }

    @Test
    void enforcesRatioRangeAndUniqueGradeNames() {
        migrate();

        grade("Lower boundary", "0.00");
        grade("Upper boundary", "1.00");
        assertConstraint("23514", "ck_creator_grades_fee_rate", () -> grade("Below zero", "-0.01"));
        assertConstraint("23514", "ck_creator_grades_fee_rate", () -> grade("Above one", "1.01"));
        assertConstraint("23505", "uk_creator_grades_name", () -> grade("Lower boundary", "0.30"));
    }

    @Test
    void requiresNormalContentAndAllowsOnlyRedactedRowsToClearIt() {
        migrate();
        long member = user("redacted_member");
        long admin = admin();
        long rejected = application(member, UUID.randomUUID());

        for (String column : new String[]{"category", "intro", "plan"}) {
            assertConstraint("23514", "ck_creator_applications_content",
                    () -> jdbc.update("UPDATE creator_applications SET " + column + " = NULL WHERE id = ?", rejected));
        }
        for (String column : new String[]{"intro", "plan"}) {
            assertConstraint("23514", "ck_creator_applications_content",
                    () -> jdbc.update("UPDATE creator_applications SET " + column + " = ? WHERE id = ?",
                            " \u00a0\u3000", rejected));
        }
        assertConstraint("23514", "ck_creator_applications_category",
                () -> jdbc.update("UPDATE creator_applications SET category = 'UNKNOWN' WHERE id = ?", rejected));

        review(rejected, "REJECTED", admin, REVIEWED_AT, "Private reason");
        long pending = application(member, UUID.randomUUID());
        assertConstraint("23514", "ck_creator_applications_content",
                () -> jdbc.update("UPDATE creator_applications SET redacted_at = ? WHERE id = ?", REDACTED_AT, pending));
        assertConstraint("23514", "ck_creator_applications_redaction_time",
                () -> redact(rejected, REVIEWED_AT.minusSeconds(1)));
        assertConstraint("23514", "ck_creator_applications_reason_presence", () -> jdbc.update("""
                UPDATE creator_applications SET intro = NULL, plan = NULL, channel_url = NULL, redacted_at = ?
                WHERE id = ?
                """, REDACTED_AT, rejected));

        var beforeRejected = row("creator_applications", rejected);
        redact(rejected, REDACTED_AT);
        redact(pending, REDACTED_AT);
        assertThat(row("creator_applications", rejected)).containsEntry("status", "REJECTED")
                .containsEntry("reviewer_admin_id", admin).containsEntry("reviewed_at", beforeRejected.get("reviewed_at"))
                .containsEntry("public_id", beforeRejected.get("public_id")).containsEntry("category", null)
                .containsEntry("intro", null).containsEntry("plan", null).containsEntry("channel_url", null)
                .containsEntry("rejection_reason", null).extractingByKey("redacted_at").isNotNull();
        assertThat(row("creator_applications", pending)).containsEntry("status", "PENDING")
                .containsEntry("reviewer_admin_id", null).containsEntry("reviewed_at", null);
    }

    @Test
    void redactingAnApprovedApplicationPreservesItsIdentityAndReferences() {
        migrate();
        long member = user("withdrawn_creator");
        long admin = admin();
        UUID publicId = UUID.randomUUID();
        long application = application(member, publicId);
        review(application, "APPROVED", admin, REVIEWED_AT, null);
        long creator = creator(member, application, null);
        long history = history(creator, admin, application);
        var beforeCreator = row("creators", creator);
        var beforeHistory = row("creator_status_histories", history);

        jdbc.update("UPDATE users SET status = 'WITHDRAWN' WHERE id = ?", member);
        redact(application, REDACTED_AT);

        assertThat(row("creator_applications", application)).containsEntry("id", application)
                .containsEntry("public_id", publicId).containsEntry("user_id", member).containsEntry("status", "APPROVED");
        assertThat(row("creators", creator)).isEqualTo(beforeCreator);
        assertThat(row("creator_status_histories", history)).isEqualTo(beforeHistory);
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
    }

    /** 크리에이터 마이그레이션(CREATOR_VERSION)까지 적용. 최신까지 올리면 뒤에 추가되는 마이그레이션마다 버전 단정이 깨짐 */
    private Flyway migrate() {
        var flyway = flyway().target(CREATOR_VERSION).load();
        flyway.migrate();
        return flyway;
    }

    private long user(String username) {
        return insertId("INSERT INTO users (username) VALUES (?) RETURNING id", username);
    }

    private long admin() {
        return insertId("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES ('creator_operator', 'fixture-hash', 'OPERATOR', 'ACTIVE') RETURNING id
                """);
    }

    private long application(long member, UUID publicId) {
        return insertId("""
                INSERT INTO creator_applications (public_id, user_id, category, intro, plan, channel_url, submitted_at)
                VALUES (?, ?, 'CAFE', 'Introduction', 'Plan', 'https://example.invalid/channel', ?) RETURNING id
                """, publicId, member, SUBMITTED_AT);
    }

    private void review(long application, String status, Long admin, OffsetDateTime time, String reason) {
        assertThat(jdbc.update("""
                UPDATE creator_applications SET status = ?, reviewer_admin_id = ?, reviewed_at = ?, rejection_reason = ?
                WHERE id = ?
                """, status, admin, time, reason, application)).isEqualTo(1);
    }

    private void redact(long application, OffsetDateTime time) {
        assertThat(jdbc.update("""
                UPDATE creator_applications SET category = NULL, intro = NULL, plan = NULL, channel_url = NULL,
                    rejection_reason = NULL, redacted_at = ?
                WHERE id = ?
                """, time, application)).isEqualTo(1);
    }

    private long creator(long user, long application, Long grade) {
        return insertId("""
                INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
                VALUES (?, ?, ?, 'APPROVED', ?) RETURNING id
                """, user, application, grade, REVIEWED_AT);
    }

    private long history(long creator, long admin, Long application) {
        return insertId("""
                INSERT INTO creator_status_histories (creator_id, status, changed_by, application_id)
                VALUES (?, 'APPROVED', ?, ?) RETURNING id
                """, creator, admin, application);
    }

    private long grade(String name, String feeRate) {
        return insertId("INSERT INTO creator_grades (name, fee_rate) VALUES (?, ?) RETURNING id",
                name, new BigDecimal(feeRate));
    }

    private long insertId(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Long.class, arguments);
    }

    private Map<String, Object> row(String table, long id) {
        return jdbc.queryForMap("SELECT * FROM " + table + " WHERE id = ?", id);
    }

    private static void assertConstraint(String sqlState, String name, ThrowingCallable statement) {
        assertThatThrownBy(statement).isInstanceOfSatisfying(DataIntegrityViolationException.class, error ->
                assertThat(error.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class, cause -> {
                    assertThat(cause.getSQLState()).isEqualTo(sqlState);
                    assertThat(cause.getMessage()).contains(name);
                }));
    }
}
