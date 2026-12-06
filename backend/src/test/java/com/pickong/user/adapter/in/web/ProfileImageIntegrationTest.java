package com.pickong.user.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** PUT · DELETE /me/profile-image 통합 테스트 (#459). 실제 PostgreSQL(용도 CHECK 포함) · 보안 필터 · 쿠키를 그대로 거칩니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProfileImageIntegrationTest {

    private static final String OLD_URL = "https://k.kakaocdn.net/social.jpg";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TokenUseCase tokenUseCase;

    private long me;
    private long other;
    private Cookie access;

    @BeforeEach
    void setUp() {
        cleanUp();
        me = jdbc.queryForObject("""
                INSERT INTO users (username, profile_image_url) VALUES ('pi_me', ?) RETURNING id
                """, Long.class, OLD_URL);
        other = jdbc.queryForObject("INSERT INTO users (username) VALUES ('pi_other') RETURNING id", Long.class);
        access = new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(me).accessToken());
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'pi\\_%')");
        jdbc.update("DELETE FROM media_files WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'pi\\_%')");
        jdbc.update("DELETE FROM users WHERE username LIKE 'pi\\_%'");
    }

    private long insertMedia(long owner, String purpose, String status) {
        String key = "profiles/" + UUID.randomUUID() + ".webp";
        String url = "PROFILE_IMAGE".equals(purpose) && "UPLOADED".equals(status) ? "https://cdn.example/public-images/" + key : null;
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, purpose, storage_key, mime_type, size_bytes, url)
                VALUES (?, ?, ?, ?, 'image/webp', 1024, ?) RETURNING id
                """, Long.class, owner, status, purpose, key, url);
    }

    private String mediaUrl(long mediaId) {
        return jdbc.queryForObject("SELECT url FROM media_files WHERE id = ?", String.class, mediaId);
    }

    private String savedUrl() {
        return jdbc.queryForObject("SELECT profile_image_url FROM users WHERE id = ?", String.class, me);
    }

    private ResultActions putImage(String json) throws Exception {
        return mvc.perform(put("/api/v1/me/profile-image").servletPath("/api/v1").with(csrf()).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("PUT: 내가 올리고 확인이 끝난 프로필 사진이면 공개 주소를 저장하고 바뀐 내 정보를 돌려준다")
    void change() throws Exception {
        long media = insertMedia(me, "PROFILE_IMAGE", "UPLOADED");

        putImage("{\"mediaId\":\"" + media + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("pi_me"))
                .andExpect(jsonPath("$.profileImageUrl").value(mediaUrl(media)));

        assertThat(savedUrl()).isEqualTo(mediaUrl(media));
    }

    @Test
    @DisplayName("PUT: 남의 사진이면 404 MEDIA_NOT_FOUND, 사진은 그대로")
    void othersMedia() throws Exception {
        long media = insertMedia(other, "PROFILE_IMAGE", "UPLOADED");

        putImage("{\"mediaId\":\"" + media + "\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));

        assertThat(savedUrl()).isEqualTo(OLD_URL);
    }

    @Test
    @DisplayName("PUT: 다른 용도(게시물) 사진이면 400 MEDIA_PURPOSE_MISMATCH")
    void wrongPurpose() throws Exception {
        long media = insertMedia(me, "FEED", "UPLOADED");

        putImage("{\"mediaId\":\"" + media + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_PURPOSE_MISMATCH"));

        assertThat(savedUrl()).isEqualTo(OLD_URL);
    }

    @Test
    @DisplayName("PUT: 업로드 확인 전이면 400 MEDIA_NOT_UPLOADED, 실패한 사진이면 409 MEDIA_UPLOAD_FAILED")
    void notConfirmed() throws Exception {
        putImage("{\"mediaId\":\"" + insertMedia(me, "PROFILE_IMAGE", "PENDING") + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_UPLOADED"));
        putImage("{\"mediaId\":\"" + insertMedia(me, "PROFILE_IMAGE", "FAILED") + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEDIA_UPLOAD_FAILED"));

        assertThat(savedUrl()).isEqualTo(OLD_URL);
    }

    @Test
    @DisplayName("PUT: mediaId가 없거나 양의 정수가 아니면 400")
    void invalidId() throws Exception {
        putImage("{}").andExpect(status().isBadRequest());
        putImage("{\"mediaId\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        putImage("{\"mediaId\":\"0\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("DELETE: 기본 이미지로 되돌린다(주소 null). 원래 없어도 200")
    void remove() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete("/api/v1/me/profile-image").servletPath("/api/v1").with(csrf()).cookie(access))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.profileImageUrl").doesNotExist());
        }

        assertThat(savedUrl()).isNull();
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(delete("/api/v1/me/profile-image").servletPath("/api/v1").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("용도 CHECK: 회원 사진은 PROFILE_IMAGE를 쓸 수 있고, 모르는 용도는 여전히 막는다")
    void purposeCheck() {
        assertThat(insertMedia(me, "PROFILE_IMAGE", "PENDING")).isPositive();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO media_files (user_id, purpose, storage_key) VALUES (?, 'NOT_A_PURPOSE', ?)
                """, me, "profiles/" + UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
