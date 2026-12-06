package com.pickong.monitoring.adapter.out.health;

import com.pickong.monitoring.application.dto.ComponentStatus;
import com.pickong.monitoring.application.dto.ComponentStatus.State;
import com.pickong.monitoring.application.port.out.HealthProbePort;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;

/** DB, Redis, 사진 저장소에 가벼운 요청을 보내 확인. 오류 내용은 응답에 싣지 않고 로그에만 남김 */
@Component
public class HealthProbeAdapter implements HealthProbePort {

    private static final Logger log = LoggerFactory.getLogger(HealthProbeAdapter.class);
    private static final Duration STORAGE_TIMEOUT = Duration.ofSeconds(3);

    private final JdbcTemplate jdbc;
    private final ObjectProvider<RedisConnectionFactory> redis;
    private final ObjectProvider<S3Client> storage;
    private final String storageEndpoint;
    private final String bucket;

    public HealthProbeAdapter(JdbcTemplate jdbc, ObjectProvider<RedisConnectionFactory> redis, ObjectProvider<S3Client> storage,
            @Value("${pickong.media.storage.endpoint:not-configured}") String storageEndpoint,
            @Value("${pickong.media.storage.public-images.bucket:}") String bucket) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.storage = storage;
        this.storageEndpoint = storageEndpoint;
        this.bucket = bucket;
    }

    @Override
    public List<ComponentStatus> probe() {
        RedisConnectionFactory redisFactory = redis.getIfAvailable();
        S3Client s3 = storageEndpoint.startsWith("http") && !bucket.isBlank() ? storage.getIfAvailable() : null;
        return List.of(
                check("데이터베이스", () -> {
                    return jdbc.execute((Connection connection) -> connection.isValid(2));
                }),
                redisFactory == null ? notConfigured("Redis") : check("Redis", () -> {
                    try (RedisConnection connection = redisFactory.getConnection()) {
                        return "PONG".equalsIgnoreCase(connection.ping());
                    }
                }),
                s3 == null ? notConfigured("사진 저장소") : check("사진 저장소", () -> {
                    s3.headBucket(request -> request.bucket(bucket)
                            .overrideConfiguration(config -> config.apiCallTimeout(STORAGE_TIMEOUT)));
                    return true;
                }));
    }

    @Override
    public long[] importRunsLast24h() {
        return jdbc.queryForObject("""
                SELECT count(*), count(*) FILTER (WHERE status = 'FAILED')
                  FROM import_extraction_runs
                 WHERE created_at >= now() - INTERVAL '24 hours'
                """, (rs, row) -> new long[] {rs.getLong(1), rs.getLong(2)});
    }

    private static ComponentStatus notConfigured(String name) {
        return new ComponentStatus(name, State.NOT_CONFIGURED, null);
    }

    private static ComponentStatus check(String name, Callable<Boolean> probe) {
        long started = System.nanoTime();
        boolean ok;
        try {
            ok = Boolean.TRUE.equals(probe.call());
        } catch (Exception e) {
            log.warn("상태 확인 실패: {}", name, e);
            ok = false;
        }
        return new ComponentStatus(name, ok ? State.UP : State.DOWN, (System.nanoTime() - started) / 1_000_000);
    }
}
