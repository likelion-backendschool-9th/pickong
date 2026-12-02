package com.pickong.savedplace.adapter.in.web;

import static com.pickong.savedplace.adapter.in.web.SavedPlacePhotoFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.media.domain.vo.MediaPurpose;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 저장 장소 사진 등록(#292) · 삭제(#293) · 바꾸기와 저장 장소 응답의 photo를 실제 보안 필터 · SQL · V48 제약으로 확인합니다.
 * 커밋 뒤 저장소 파일 삭제와 동시 요청은 트랜잭션 없이 돌아야 해서 SavedPlacePhotoCommitIntegrationTest에 있습니다.
 * PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedPlacePhotoFixtures.FakeStorageConfig.class})
@Transactional
class SavedPlacePhotoIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entityManager;

    private SavedPlacePhotoFixtures fx;
    private long me;
    private long other;
    private long place;
    private long mySaved;

    @BeforeEach
    void setUp() {
        fx = new SavedPlacePhotoFixtures(jdbc);
        me = fx.user();
        other = fx.user();
        place = fx.systemPlace("기본 사진이 있는 SYSTEM 장소");
        mySaved = fx.savedPlace(me, place);
    }

    // ── 등록 (#292) ─────────────────────────────────────────

    @Test
    @DisplayName("등록: SYSTEM 장소(기본 사진 있음)에도 내 사진을 붙이고 201 { id, url(서명), createdAt }, 순서 0")
    void addPhoto() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        String key = fx.storageKey(media);

        add(me, mySaved, media)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.url").value(startsWith("https://signed.example/" + key + "?at=")))
                .andExpect(jsonPath("$.createdAt").exists());

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ? AND media_id = ? AND position = 0",
                mySaved, media)).isOne();
    }

    @Test
    @DisplayName("등록 · 삭제: 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(api(post("/api/v1/saved-places/" + mySaved + "/photos")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":1}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(api(delete("/api/v1/saved-places/" + mySaved + "/photos/1")).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(api(put("/api/v1/saved-places/" + mySaved + "/photos/1")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("등록: 남의 저장 장소 · 없는 저장 장소 · 숫자가 아닌 id는 404 SAVED_PLACE_NOT_FOUND")
    void addToOthersSavedPlace() throws Exception {
        long othersSaved = fx.savedPlace(other, place);
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);

        add(me, othersSaved, media).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_NOT_FOUND"));
        add(me, 9_999_999L, media).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_NOT_FOUND"));
        mvc.perform(asMember(me, post("/api/v1/saved-places/abc/photos")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaId\":" + media + "}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_NOT_FOUND"));
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE media_id = ?", media)).isZero();
    }

    @Test
    @DisplayName("등록: mediaId가 없거나 양수가 아니면 400 INVALID_INPUT")
    void addInvalidBody() throws Exception {
        for (String body : new String[] {"{}", "{\"mediaId\":null}", "{\"mediaId\":0}", "{\"mediaId\":-1}"}) {
            mvc.perform(asMember(me, post("/api/v1/saved-places/" + mySaved + "/photos")).contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }

    @Test
    @DisplayName("등록: 남의 사진 404, 게시물 · 채팅 사진 400 MEDIA_PURPOSE_MISMATCH, 확인 전 400, 실패한 사진 409")
    void addInvalidMedia() throws Exception {
        add(me, mySaved, fx.media(other, MediaPurpose.SAVED_PLACE))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));
        add(me, mySaved, fx.media(me, MediaPurpose.FEED))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_PURPOSE_MISMATCH"));
        add(me, mySaved, fx.media(me, MediaPurpose.MESSAGE))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_PURPOSE_MISMATCH"));
        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE, "PENDING"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_NOT_UPLOADED"));
        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE, "FAILED"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MEDIA_UPLOAD_FAILED"));
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", mySaved)).isZero();
    }

    @Test
    @DisplayName("등록: 이미 1장 있으면 409 SAVED_PLACE_PHOTO_LIMIT (지금은 장소당 1장)")
    void addOverLimit() throws Exception {
        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE)).andExpect(status().isCreated());

        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_LIMIT"));
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", mySaved)).isOne();
    }

    @Test
    @DisplayName("등록: 이미 다른 저장 장소에 붙은 사진은 409 PHOTO_ALREADY_ATTACHED")
    void addAttachedMedia() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        long anotherSaved = fx.savedPlace(me, fx.systemPlace("다른 장소"));
        add(me, mySaved, media).andExpect(status().isCreated());

        add(me, anotherSaved, media)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHOTO_ALREADY_ATTACHED"));
    }

    // ── 저장 장소 응답의 photo (#292) ──────────────────────────

    @Test
    @DisplayName("조회: GET /saved-places에 내 사진(서명 주소)과 기본 사진이 함께, 사진이 없는 장소는 photo=null")
    void listIncludesPhoto() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = photoIdOf(add(me, mySaved, media));
        fx.savedPlace(me, fx.systemPlace("사진 없는 장소"));

        mvc.perform(asMember(me, get("/api/v1/saved-places")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + mySaved + "')].photo.id").value(hasItem(photoId)))
                .andExpect(jsonPath("$[?(@.id == '" + mySaved + "')].photo.url").value(hasItem(containsString(fx.storageKey(media)))))
                .andExpect(jsonPath("$[?(@.id == '" + mySaved + "')].place.imageUrl").value(hasItem("https://default/photo.jpg")))
                .andExpect(jsonPath("$[?(@.place.name == '사진 없는 장소')].photo").value(hasItem(nullValue())));
    }

    @Test
    @DisplayName("조회: PATCH /saved-places 응답과 GET /places/{placeId}의 saved에도 photo가 있음")
    void patchAndDetailIncludePhoto() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        add(me, mySaved, media).andExpect(status().isCreated());

        mvc.perform(asMember(me, patch("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + mySaved + "\"],\"visitStatus\":\"VISITED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].photo.url").value(containsString(fx.storageKey(media))));
        mvc.perform(asMember(me, get("/api/v1/places/" + fx.placePublicId(place))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.photo.url").value(containsString(fx.storageKey(media))))
                .andExpect(jsonPath("$.place.imageUrl").value("https://default/photo.jpg"));
    }

    @Test
    @DisplayName("조회: 다른 회원의 응답에는 내 사진이 섞이지 않음 (같은 장소를 저장해도 각자 사진)")
    void othersDoNotSeeMyPhoto() throws Exception {
        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE)).andExpect(status().isCreated());
        fx.savedPlace(other, place);

        mvc.perform(asMember(other, get("/api/v1/places/" + fx.placePublicId(place))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.photo").isEmpty());
    }

    // ── 삭제 (#293) ─────────────────────────────────────────

    @Test
    @DisplayName("삭제: 204, 연결과 사진 기록이 모두 지워지고 같은 장소에 새 사진을 다시 올릴 수 있음")
    void removePhoto() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = photoIdOf(add(me, mySaved, media));

        remove(me, mySaved, photoId).andExpect(status().isNoContent());
        entityManager.flush();

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", mySaved)).isZero();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", media)).isZero();
        add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE)).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("삭제: 남의 저장 장소 404 SAVED_PLACE_NOT_FOUND, 다른 장소의 사진 · 없는 사진 · 숫자가 아닌 id는 404 SAVED_PLACE_PHOTO_NOT_FOUND")
    void removeGuards() throws Exception {
        long othersSaved = fx.savedPlace(other, place);
        String othersPhoto = photoIdOf(add(other, othersSaved, fx.media(other, MediaPurpose.SAVED_PLACE)));
        long anotherSaved = fx.savedPlace(me, fx.systemPlace("다른 장소"));
        String anotherPhoto = photoIdOf(add(me, anotherSaved, fx.media(me, MediaPurpose.SAVED_PLACE)));

        remove(me, othersSaved, othersPhoto)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_NOT_FOUND"));
        remove(me, mySaved, othersPhoto)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_NOT_FOUND"));
        remove(me, mySaved, anotherPhoto)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_NOT_FOUND"));
        remove(me, mySaved, "9999999")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_NOT_FOUND"));
        remove(me, mySaved, "abc")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_NOT_FOUND"));
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos")).isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("저장 장소 삭제: 연결은 CASCADE로 지워지고 사진 기록은 남음 (정리 스케줄러 #307 대상)")
    void deletingSavedPlaceCascadesLink() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        add(me, mySaved, media).andExpect(status().isCreated());

        mvc.perform(asMember(me, delete("/api/v1/saved-places")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[\"" + mySaved + "\"]}"))
                .andExpect(status().isNoContent());
        entityManager.flush();

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE media_id = ?", media)).isZero();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", media)).isOne();
    }

    @Test
    @DisplayName("게시물 사진 삭제 API(DELETE /media/{id})로는 저장 장소 사진을 지울 수 없음 400")
    void mediaDeleteRejectsSavedPlacePhoto() throws Exception {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);

        mvc.perform(asMember(me, delete("/api/v1/media/" + media)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_PURPOSE_MISMATCH"));
    }

    // ── 바꾸기 ─────────────────────────────────────────────

    @Test
    @DisplayName("바꾸기: 200, 같은 사진 id · 순서 0에 새 사진(서명 주소)으로 바뀌고 기존 사진 기록은 지워짐")
    void replacePhoto() throws Exception {
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = photoIdOf(add(me, mySaved, oldMedia));
        long newMedia = fx.media(me, MediaPurpose.SAVED_PLACE);

        replace(me, mySaved, photoId, newMedia)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(photoId))
                .andExpect(jsonPath("$.url").value(startsWith("https://signed.example/" + fx.storageKey(newMedia) + "?at=")))
                .andExpect(jsonPath("$.createdAt").exists());
        entityManager.flush();

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE id = ? AND saved_place_id = ? AND media_id = ? AND position = 0",
                Long.parseLong(photoId), mySaved, newMedia)).isOne();
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", mySaved)).isOne();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isZero();
        mvc.perform(asMember(me, get("/api/v1/places/" + fx.placePublicId(place))))
                .andExpect(jsonPath("$.saved.photo.url").value(containsString(fx.storageKey(newMedia))));
    }

    @Test
    @DisplayName("바꾸기: 남의 저장 장소 404 SAVED_PLACE_NOT_FOUND, 다른 장소의 사진 · 없는 사진 · 숫자가 아닌 id는 404 SAVED_PLACE_PHOTO_NOT_FOUND")
    void replaceGuards() throws Exception {
        long othersSaved = fx.savedPlace(other, place);
        String othersPhoto = photoIdOf(add(other, othersSaved, fx.media(other, MediaPurpose.SAVED_PLACE)));
        long anotherSaved = fx.savedPlace(me, fx.systemPlace("다른 장소"));
        String anotherPhoto = photoIdOf(add(me, anotherSaved, fx.media(me, MediaPurpose.SAVED_PLACE)));
        long newMedia = fx.media(me, MediaPurpose.SAVED_PLACE);

        replace(me, othersSaved, othersPhoto, newMedia)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_NOT_FOUND"));
        for (String photoId : new String[] {othersPhoto, anotherPhoto, "9999999", "abc"}) {
            replace(me, mySaved, photoId, newMedia)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SAVED_PLACE_PHOTO_NOT_FOUND"));
        }
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE media_id = ?", newMedia)).isZero();
    }

    @Test
    @DisplayName("바꾸기: mediaId가 없거나 양수가 아니면 400 INVALID_INPUT")
    void replaceInvalidBody() throws Exception {
        String photoId = photoIdOf(add(me, mySaved, fx.media(me, MediaPurpose.SAVED_PLACE)));
        for (String body : new String[] {"{}", "{\"mediaId\":null}", "{\"mediaId\":0}"}) {
            mvc.perform(asMember(me, put("/api/v1/saved-places/" + mySaved + "/photos/" + photoId))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }

    @Test
    @DisplayName("바꾸기: 새 사진이 남의 사진 · 게시물 사진 · 확인 전이면 실패하고 기존 사진은 그대로 남음")
    void replaceWithInvalidMediaKeepsOldPhoto() throws Exception {
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = photoIdOf(add(me, mySaved, oldMedia));

        replace(me, mySaved, photoId, fx.media(other, MediaPurpose.SAVED_PLACE))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));
        replace(me, mySaved, photoId, fx.media(me, MediaPurpose.FEED))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_PURPOSE_MISMATCH"));
        replace(me, mySaved, photoId, fx.media(me, MediaPurpose.SAVED_PLACE, "PENDING"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MEDIA_NOT_UPLOADED"));

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE id = ? AND media_id = ?",
                Long.parseLong(photoId), oldMedia)).isOne();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isOne();
    }

    @Test
    @DisplayName("바꾸기: 다른 장소에 붙은 사진 · 지금 사진과 같은 사진은 409 PHOTO_ALREADY_ATTACHED")
    void replaceWithAttachedMedia() throws Exception {
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = photoIdOf(add(me, mySaved, oldMedia));
        long attachedElsewhere = fx.media(me, MediaPurpose.SAVED_PLACE);
        add(me, fx.savedPlace(me, fx.systemPlace("다른 장소")), attachedElsewhere).andExpect(status().isCreated());

        replace(me, mySaved, photoId, attachedElsewhere)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHOTO_ALREADY_ATTACHED"));
        replace(me, mySaved, photoId, oldMedia)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHOTO_ALREADY_ATTACHED"));
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isOne();
    }

    // ── 업로드 · DB 제약 ───────────────────────────────────────

    @Test
    @DisplayName("업로드 발급: purpose SAVED_PLACE면 saved-places/ 파일 이름으로 201")
    void presignedForSavedPlace() throws Exception {
        mvc.perform(asMember(me, post("/api/v1/media/presigned")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/webp\",\"sizeBytes\":10,\"purpose\":\"SAVED_PLACE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadUrl").value(startsWith("signed:saved-places/")));
    }

    // 제약 위반 뒤에는 같은 트랜잭션의 다음 문장이 모두 거부되므로(PostgreSQL) 제약마다 테스트를 나눕니다.

    @Test
    @DisplayName("DB(V48): 사진 한 장은 저장 장소 하나에만 (UNIQUE media_id)")
    void uniqueMedia() {
        long media = linkDirectly(mySaved);
        long anotherSaved = fx.savedPlace(me, fx.systemPlace("다른 장소"));

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", anotherSaved, media))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("DB(V48): 같은 저장 장소에서 순서는 겹칠 수 없음 (UNIQUE saved_place_id, position)")
    void uniquePosition() {
        linkDirectly(mySaved);
        long second = fx.media(me, MediaPurpose.SAVED_PLACE);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", mySaved, second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("DB(V48): 저장 장소에 연결된 사진 기록은 지울 수 없음 (FK RESTRICT)")
    void mediaRestrict() {
        long media = linkDirectly(mySaved);

        assertThatThrownBy(() -> jdbc.update("DELETE FROM media_files WHERE id = ?", media))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** API를 거치지 않고 순서 0으로 바로 연결 (제약 확인용) */
    private long linkDirectly(long savedPlaceId) {
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        jdbc.update("INSERT INTO saved_place_photos (saved_place_id, media_id, position) VALUES (?, ?, 0)", savedPlaceId, media);
        return media;
    }

    // ── 요청 도우미 ─────────────────────────────────────────

    private ResultActions add(long userId, long savedPlaceId, long mediaId) throws Exception {
        return mvc.perform(asMember(userId, post("/api/v1/saved-places/" + savedPlaceId + "/photos"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":" + mediaId + "}"));
    }

    private ResultActions remove(long userId, long savedPlaceId, String photoId) throws Exception {
        return mvc.perform(asMember(userId, delete("/api/v1/saved-places/" + savedPlaceId + "/photos/" + photoId)));
    }

    private ResultActions replace(long userId, long savedPlaceId, String photoId, long mediaId) throws Exception {
        return mvc.perform(asMember(userId, put("/api/v1/saved-places/" + savedPlaceId + "/photos/" + photoId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":" + mediaId + "}"));
    }

    private String photoIdOf(ResultActions created) throws Exception {
        String body = created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }

    private static MockHttpServletRequestBuilder asMember(long userId, MockHttpServletRequestBuilder builder) {
        return api(builder).with(csrf()).with(authentication(member(userId)));
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1");
    }
}
