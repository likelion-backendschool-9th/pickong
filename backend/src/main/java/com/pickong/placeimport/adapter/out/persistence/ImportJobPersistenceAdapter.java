package com.pickong.placeimport.adapter.out.persistence;

import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.port.out.ImportJobPersistencePort;
import com.pickong.placeimport.domain.model.ImportJob;
import com.pickong.placeimport.domain.vo.ImportFailure;
import com.pickong.placeimport.domain.vo.ImportJobStatus;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * import_jobs. 후보 목록은 result(JSONB)에 {@code {"candidates": [...]}}로 저장합니다(8.1 #5의 b안).
 * 상태를 바꾸는 문장은 모두 {@code status = 'RUNNING'} 조건을 붙여, 그만둔 작업에 실행 결과가 덮어써지지 않게 합니다.
 */
@Component
public class ImportJobPersistenceAdapter implements ImportJobPersistencePort {

    private static final TypeReference<StoredResult> RESULT_TYPE = new TypeReference<>() {
    };

    private static final String COLUMNS = """
            id, user_id, source_type, source_value, normalized_url, platform, status, step, failure_code,
            cache_hit, created_at, finished_at
            """;

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public ImportJobPersistenceAdapter(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public long insert(ImportJob job, List<ImportCandidate> candidates) {
        ImportSource source = job.getSource();
        return jdbc.queryForObject("""
                INSERT INTO import_jobs (user_id, source_type, source_value, normalized_url, platform, status, step,
                                         failure_code, result, cache_hit, created_at, updated_at, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?)
                RETURNING id
                """, Long.class,
                job.getUserId(), source.type().name(), source.value(), source.normalizedUrl(),
                source.platform() == null ? null : source.platform().name(),
                job.getStatus().name(), job.getStep(),
                job.getFailure() == null ? null : job.getFailure().name(),
                candidates == null ? null : toJson(candidates),
                job.isCacheHit(), job.getCreatedAt(), job.getCreatedAt(), job.getFinishedAt());
    }

    @Override
    public Optional<ImportJob> findById(long jobId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM import_jobs WHERE id = ?", (rs, rowNum) -> toJob(rs), jobId)
                .stream().findFirst();
    }

    @Override
    public List<ImportCandidate> findCandidates(long jobId) {
        return jdbc.query("SELECT result FROM import_jobs WHERE id = ? AND status = 'DONE'",
                        (rs, rowNum) -> rs.getString("result"), jobId)
                .stream().findFirst()
                .map(this::fromJson)
                .orElse(List.of());
    }

    @Override
    public boolean updateIfRunning(ImportJob job) {
        return jdbc.update("""
                UPDATE import_jobs
                   SET status = ?, step = ?, failure_code = ?, finished_at = ?, updated_at = ?
                 WHERE id = ? AND status = 'RUNNING'
                """,
                job.getStatus().name(), job.getStep(),
                job.getFailure() == null ? null : job.getFailure().name(),
                job.getFinishedAt(), OffsetDateTime.now(clock), job.getId()) > 0;
    }

    @Override
    public boolean completeIfRunning(ImportJob job, List<ImportCandidate> candidates) {
        if (job.getStatus() != ImportJobStatus.DONE) {
            throw new IllegalArgumentException("끝난(DONE) 작업만 결과를 저장합니다.");
        }
        return jdbc.update("""
                UPDATE import_jobs
                   SET status = 'DONE', step = ?, result = CAST(? AS jsonb), finished_at = ?, updated_at = ?
                 WHERE id = ? AND status = 'RUNNING'
                """,
                job.getStep(), toJson(candidates), job.getFinishedAt(), OffsetDateTime.now(clock), job.getId()) > 0;
    }

    @Override
    public int countRunning(long userId) {
        return count("SELECT count(*) FROM import_jobs WHERE user_id = ? AND status = 'RUNNING'", userId);
    }

    @Override
    public int countRequestedSince(long userId, OffsetDateTime since) {
        return count("SELECT count(*) FROM import_jobs WHERE user_id = ? AND created_at >= ? AND NOT cache_hit",
                userId, since);
    }

    /** 트랜잭션 범위 advisory 잠금. 키는 다른 기능의 잠금과 겹치지 않게 'place-import:' + 회원 id를 해시합니다. */
    @Override
    public void lockRequestsOf(long userId) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "place-import:" + userId);
    }

    @Override
    public Optional<Long> findRecentDoneOf(long userId, String normalizedUrl, OffsetDateTime since) {
        return jdbc.query("""
                        SELECT id FROM import_jobs
                         WHERE user_id = ? AND normalized_url = ? AND status = 'DONE' AND finished_at >= ?
                         ORDER BY finished_at DESC, id DESC
                         LIMIT 1
                        """, (rs, rowNum) -> rs.getLong("id"), userId, normalizedUrl, since)
                .stream().findFirst();
    }

    /** 재사용한 작업의 결과는 다시 재사용하지 않습니다(그러면 재사용 기간이 끝없이 늘어남). */
    @Override
    public Optional<List<ImportCandidate>> findRecentCandidates(String normalizedUrl, OffsetDateTime since) {
        return jdbc.query("""
                        SELECT result FROM import_jobs
                         WHERE normalized_url = ? AND status = 'DONE' AND NOT cache_hit AND finished_at >= ?
                         ORDER BY finished_at DESC
                         LIMIT 1
                        """, (rs, rowNum) -> rs.getString("result"), normalizedUrl, since)
                .stream().findFirst()
                .map(this::fromJson);
    }

    @Override
    public int failStaleRunning(OffsetDateTime updatedBefore, ImportFailure failure, OffsetDateTime now) {
        return jdbc.update("""
                UPDATE import_jobs
                   SET status = 'FAILED', failure_code = ?, finished_at = ?, updated_at = ?
                 WHERE status = 'RUNNING' AND updated_at < ?
                """, failure.name(), now, now, updatedBefore);
    }

    @Override
    public int deleteFinishedCreatedBefore(OffsetDateTime createdBefore) {
        return jdbc.update("DELETE FROM import_jobs WHERE status <> 'RUNNING' AND created_at < ?", createdBefore);
    }

    private int count(String sql, Object... args) {
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count == null ? 0 : count;
    }

    private String toJson(List<ImportCandidate> candidates) {
        return json.writeValueAsString(new StoredResult(candidates));
    }

    private List<ImportCandidate> fromJson(String result) {
        if (result == null) {
            return List.of();
        }
        StoredResult stored = json.readValue(result, RESULT_TYPE);
        return stored.candidates() == null ? List.of() : stored.candidates();
    }

    private static ImportJob toJob(ResultSet rs) throws SQLException {
        ImportSource.Type type = ImportSource.Type.valueOf(rs.getString("source_type"));
        String platform = rs.getString("platform");
        ImportSource source = new ImportSource(type, rs.getString("source_value"), rs.getString("normalized_url"),
                platform == null ? null : SourcePlatform.valueOf(platform));
        return ImportJob.restore(
                rs.getLong("id"),
                rs.getLong("user_id"),
                source,
                rs.getBoolean("cache_hit"),
                rs.getObject("created_at", OffsetDateTime.class),
                ImportJobStatus.valueOf(rs.getString("status")),
                rs.getInt("step"),
                failure(rs.getString("failure_code")),
                rs.getObject("finished_at", OffsetDateTime.class));
    }

    /** 나중에 없어진 사유 코드가 남아 있어도 읽을 수 있게 모르는 값은 UNKNOWN으로 봅니다. */
    private static ImportFailure failure(String code) {
        if (code == null) {
            return null;
        }
        try {
            return ImportFailure.valueOf(code);
        } catch (IllegalArgumentException e) {
            return ImportFailure.UNKNOWN;
        }
    }

    /** result 컬럼 모양. 나중에 필드를 더할 수 있게 목록을 객체로 감쌉니다. */
    record StoredResult(List<ImportCandidate> candidates) {
    }
}
