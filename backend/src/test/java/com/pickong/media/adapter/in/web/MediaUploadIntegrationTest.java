package com.pickong.media.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.media.TestImages;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.vo.MediaPurpose;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사진 업로드 API를 실제 보안 필터와 DB(V21 media_files)로 확인함
 * 저장소만 메모리 가짜(FakeStorage)로 바꿔서 네트워크 없이 돌아감. PostGIS 컨테이너가 필요함
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, MediaUploadIntegrationTest.FakeStorageConfig.class})
@Transactional
class MediaUploadIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FakeStorage storage;

    @Autowired
    EntityManager entityManager;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
    }

    @Test
    @DisplayName("발급: 201, PENDING 기록이 로그인 사용자 이름으로 저장되고 Presigned URL과 Content-Type을 돌려줌")
    void issue() throws Exception {
        String body = issue(me, "image/jpeg", 2048)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadHeaders['Content-Type']").value("image/jpeg"))
                .andExpect(jsonPath("$.uploadHeaders['If-None-Match']").value("*"))
                .andReturn().getResponse().getContentAsString();
        long mediaId = ((Number) JsonPath.read(body, "$.mediaId")).longValue();

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM media_files WHERE id = ?", mediaId);
        assertThat(row.get("user_id")).isEqualTo(me);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("size_bytes")).isEqualTo(2048L);
        assertThat((String) row.get("storage_key")).startsWith("feeds/").endsWith(".jpg");
        assertThat(JsonPath.<String>read(body, "$.uploadUrl")).isEqualTo("signed:" + row.get("storage_key"));
    }

    @Test
    @DisplayName("발급: 허용하지 않는 종류 400 MEDIA_TYPE_NOT_ALLOWED, 10MB 초과 400 MEDIA_TOO_LARGE, 기록은 안 남음")
    void issueRejectsInvalidFile() throws Exception {
        issue(me, "image/gif", 2048)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_TYPE_NOT_ALLOWED"));
        issue(me, "image/jpeg", 10L * 1024 * 1024 + 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_TOO_LARGE"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM media_files WHERE user_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("발급: 저장소 설정이 없는 서버면 503 MEDIA_STORAGE_UNAVAILABLE, 기록은 안 남음")
    void issueWithoutStorageConfig() throws Exception {
        storage.configured = false;
        try {
            issue(me, "image/jpeg", 2048)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("MEDIA_STORAGE_UNAVAILABLE"));
        } finally {
            storage.configured = true;
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM media_files WHERE user_id = ?", Integer.class, me)).isZero();
    }

    @Test
    @DisplayName("발급: 크기가 없으면 400")
    void issueRequiresSize() throws Exception {
        mvc.perform(post("/api/v1/media/presigned").servletPath("/api/v1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\": \"image/jpeg\"}")
                        .with(csrf())
                        .with(authentication(member(me))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("발급, 확인 모두 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(post("/api/v1/media/presigned").servletPath("/api/v1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\": \"image/jpeg\", \"sizeBytes\": 2048}")
                        .with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/media/1/confirm").servletPath("/api/v1").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("채팅 사진: purpose MESSAGE면 채팅 저장소 messages/에 서명하고, 확인하면 공개 주소 없이(url null) UPLOADED")
    void issueAndConfirmMessagePhoto() throws Exception {
        String body = issueWithPurpose(me, "\"MESSAGE\"")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long mediaId = ((Number) JsonPath.read(body, "$.mediaId")).longValue();
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM media_files WHERE id = ?", mediaId);
        assertThat(row.get("purpose")).isEqualTo("MESSAGE");
        assertThat((String) row.get("storage_key")).startsWith("messages/").endsWith(".webp");
        assertThat(JsonPath.<String>read(body, "$.uploadUrl")).isEqualTo("signed:MESSAGE:" + row.get("storage_key"));

        storage.put((String) row.get("storage_key"), 2048, "image/webp");
        confirm(me, mediaId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(nullValue()));
    }

    @Test
    @DisplayName("발급: purpose를 빼면 게시물(FEED), 모르는 값이면 400 INVALID_INPUT")
    void issuePurposeValues() throws Exception {
        String body = issueWithPurpose(me, "null").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long mediaId = ((Number) JsonPath.read(body, "$.mediaId")).longValue();
        assertThat(jdbc.queryForObject("SELECT purpose FROM media_files WHERE id = ?", String.class, mediaId)).isEqualTo("FEED");

        issueWithPurpose(me, "\"PROFILE\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("확인 성공: 저장소에 같은 파일이 있으면 200, DB가 UPLOADED로 바뀜. 게시물 사진은 비공개라 공개 주소 없음 (#231)")
    void confirm() throws Exception {
        long mediaId = issueAndGetId(me, "image/png", 4096);
        String key = jdbc.queryForObject("SELECT storage_key FROM media_files WHERE id = ?", String.class, mediaId);
        storage.put(key, 4096, "image/png");

        confirm(me, mediaId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mediaId").value(mediaId))
                .andExpect(jsonPath("$.url").doesNotExist())
                .andExpect(jsonPath("$.sizeBytes").value(4096));

        // 테스트 트랜잭션 안이라 JPA가 아직 보내지 않은 UPDATE를 JDBC로 읽기 전에 내보냄
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT status FROM media_files WHERE id = ?", String.class, mediaId))
                .isEqualTo("UPLOADED");
        assertThat(jdbc.queryForObject("SELECT url FROM media_files WHERE id = ?", String.class, mediaId)).isNull();
    }

    @Test
    @DisplayName("확인: 남의 사진은 404 MEDIA_NOT_FOUND, 상태는 그대로")
    void confirmOthersMedia() throws Exception {
        long mediaId = issueAndGetId(me, "image/png", 4096);

        confirm(other, mediaId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));
        assertThat(jdbc.queryForObject("SELECT status FROM media_files WHERE id = ?", String.class, mediaId))
                .isEqualTo("PENDING");
    }

    /**
     * 오류를 돌려줘도 FAILED가 커밋되는지 보려면 진짜 커밋이 일어나야 해서 테스트 트랜잭션을 끄고 돌림
     * 그래서 이 테스트가 만든 행은 끝에 직접 지움
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("확인: 크기가 다르면 400 MEDIA_FILE_MISMATCH, 저장소 삭제까지 실패해도 FAILED는 커밋됨 (롤백 안 됨)")
    void confirmMismatchCommitsFailed() throws Exception {
        try {
            long mediaId = issueAndGetId(me, "image/png", 4096);
            String key = jdbc.queryForObject("SELECT storage_key FROM media_files WHERE id = ?", String.class, mediaId);
            storage.put(key, 1, "image/png");
            storage.failDelete = true;

            confirm(me, mediaId)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEDIA_FILE_MISMATCH"));

            assertThat(jdbc.queryForObject("SELECT status FROM media_files WHERE id = ?", String.class, mediaId))
                    .isEqualTo("FAILED");
        } finally {
            storage.failDelete = false;
            for (long userId : List.of(me, other)) {
                jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
                jdbc.update("DELETE FROM user_terms_agreements WHERE user_id = ?", userId);
                jdbc.update("DELETE FROM users WHERE id = ?", userId);
            }
        }
    }

    /** FAILED가 커밋되는지 보려고 위와 같이 테스트 트랜잭션을 끄고 돌림 */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("게시물 사진 내용 확인 (#182): 긴 변이 4096px를 넘으면 400 MEDIA_IMAGE_TOO_LARGE, 내용이 그 형식이 아니면 400 MEDIA_FILE_MISMATCH, 둘 다 FAILED 커밋")
    void confirmFeedContentChecks() throws Exception {
        try {
            long huge = issueAndGetId(me, "image/png", 4096);
            storage.put(key(huge), "image/png", TestImages.png(4096, 20000, 20000));
            long fake = issueAndGetId(me, "image/jpeg", 4096);
            storage.put(key(fake), "image/jpeg", "<html>".repeat(1000).substring(0, 4096).getBytes());

            confirm(me, huge)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEDIA_IMAGE_TOO_LARGE"));
            confirm(me, fake)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MEDIA_FILE_MISMATCH"));

            assertThat(jdbc.queryForList("SELECT status FROM media_files WHERE id IN (?, ?)", String.class, huge, fake))
                    .containsOnly("FAILED");
        } finally {
            for (long userId : List.of(me, other)) {
                jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
                jdbc.update("DELETE FROM user_terms_agreements WHERE user_id = ?", userId);
                jdbc.update("DELETE FROM users WHERE id = ?", userId);
            }
        }
    }

    private String key(long mediaId) {
        return jdbc.queryForObject("SELECT storage_key FROM media_files WHERE id = ?", String.class, mediaId);
    }

    private ResultActions issue(long userId, String contentType, long sizeBytes) throws Exception {
        return mvc.perform(post("/api/v1/media/presigned").servletPath("/api/v1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"contentType\": \"" + contentType + "\", \"sizeBytes\": " + sizeBytes + "}")
                .with(csrf())
                .with(authentication(member(userId))));
    }

    /** @param purposeJson JSON 값 그대로 ("\"MESSAGE\"", "null" 등) */
    private ResultActions issueWithPurpose(long userId, String purposeJson) throws Exception {
        return mvc.perform(post("/api/v1/media/presigned").servletPath("/api/v1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"contentType\": \"image/webp\", \"sizeBytes\": 2048, \"purpose\": " + purposeJson + "}")
                .with(csrf())
                .with(authentication(member(userId))));
    }

    private long issueAndGetId(long userId, String contentType, long sizeBytes) throws Exception {
        String body = issue(userId, contentType, sizeBytes).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.mediaId")).longValue();
    }

    private ResultActions confirm(long userId, long mediaId) throws Exception {
        return mvc.perform(post("/api/v1/media/" + mediaId + "/confirm").servletPath("/api/v1")
                .with(csrf())
                .with(authentication(member(userId))));
    }

    private long insertUser() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @TestConfiguration
    static class FakeStorageConfig {
        // 진짜 S3StorageAdapter 대신 이 가짜를 쓰게 함
        @Bean
        @Primary
        FakeStorage fakeStorage() {
            return new FakeStorage();
        }
    }

    /** 저장소 대신 메모리 Map */
    static class FakeStorage implements ObjectStoragePort {
        private final Map<String, StoredObject> objects = new ConcurrentHashMap<>();
        /** 파일 내용 (#182 게시물 사진 확인이 앞뒤를 읽음) */
        private final Map<String, byte[]> contents = new ConcurrentHashMap<>();
        volatile boolean configured = true;
        volatile boolean failDelete;

        /** 그 종류에 맞는 사진 바이트로 저장 (가로 800, 세로 600) */
        void put(String key, long size, String type) {
            put(key, type, TestImages.of(type, (int) size));
        }

        /** 내용을 직접 정해 저장. HEAD 크기는 내용 길이 */
        void put(String key, String type, byte[] content) {
            objects.put(key, new StoredObject(content.length, type, "\"etag\""));
            contents.put(key, content);
        }

        @Override
        public boolean isConfigured(MediaPurpose purpose) {
            return configured;
        }

        @Override
        public UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength) {
            String bucket = purpose == MediaPurpose.MESSAGE ? "MESSAGE:" : "";
            return new UploadUrl("signed:" + bucket + key, Map.of("Content-Type", contentType, "If-None-Match", "*"));
        }

        @Override
        public Optional<StoredObject> findObject(MediaPurpose purpose, String key) {
            return Optional.ofNullable(objects.get(key));
        }

        @Override
        public Optional<byte[]> readRange(MediaPurpose purpose, String key, String etag, long offset, int length) {
            byte[] content = contents.get(key);
            return content == null ? Optional.empty()
                    : Optional.of(Arrays.copyOfRange(content, (int) offset, (int) offset + length));
        }

        @Override
        public void deleteObject(MediaPurpose purpose, String key) {
            if (failDelete) {
                throw new IllegalStateException("저장소 연결 실패 흉내");
            }
            objects.remove(key);
            contents.remove(key);
        }

        @Override
        public String publicUrl(MediaPurpose purpose, String key) {
            return "https://pub.example/" + key;
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key) {
            return new DownloadUrl("https://private.example/" + key + "?signed", java.time.Duration.ofMinutes(10));
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key, java.time.Instant signedAt) {
            return new DownloadUrl("https://private.example/" + key + "?at=" + signedAt.getEpochSecond(), java.time.Duration.ofHours(1));
        }
    }
}
