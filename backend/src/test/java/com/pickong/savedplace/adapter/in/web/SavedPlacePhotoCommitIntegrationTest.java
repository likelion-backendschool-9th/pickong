package com.pickong.savedplace.adapter.in.web;

import static com.pickong.savedplace.adapter.in.web.SavedPlacePhotoFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willThrow;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import com.pickong.media.application.port.out.OrphanMediaQueryPort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 저장 장소 사진에서 커밋이 필요한 동작 (#292 · #293). 테스트 트랜잭션 없이 실제로 커밋하고 끝나면 직접 지웁니다.
 * <ul>
 *   <li>사진 삭제 · 바꾸기 후 저장소 파일 → 기록은 커밋된 뒤에 지움. 파일 삭제가 실패하면 기록이 남아 정리 스케줄러가 다시 지움</li>
 *   <li>사진 바꾸기는 한 트랜잭션: 중간에 실패하면 기존 사진이 그대로 남고, 성공하면 기존 파일을 커밋 뒤에 지움</li>
 *   <li>저장 장소 행 · 사진 행 잠금으로 동시 요청에도 1장 제한 · 사진 중복이 지켜짐</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SavedPlacePhotoFixtures.FakeStorageConfig.class})
class SavedPlacePhotoCommitIntegrationTest {

    private static final int ROUNDS = 10;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SavedPlacePhotoFixtures.RecordingStorage storage;

    /** 바꾸기에서 연결을 바꾼 뒤 기존 사진 삭제가 실패하는 경우를 만듦. 다른 테스트에서는 실제 동작 그대로 */
    @MockitoSpyBean
    MediaDeleteUseCase mediaDelete;

    /** 남은 기록이 정리 스케줄러가 고르는 대상인지 확인 */
    @Autowired
    OrphanMediaQueryPort cleanup;

    private SavedPlacePhotoFixtures fx;
    private final List<Long> users = new ArrayList<>();
    private final List<Long> places = new ArrayList<>();
    private long me;

    @BeforeEach
    void setUp() {
        fx = new SavedPlacePhotoFixtures(jdbc);
        me = fx.user();
        users.add(me);
        storage.deletedKeys.clear();
        storage.failDelete = false;
    }

    @AfterEach
    void cleanUp() {
        storage.failDelete = false;
        fx.cleanUp(users, places);
    }

    @Test
    @DisplayName("삭제: 커밋된 뒤 저장소 파일을 지움")
    void deletesFileAfterCommit() throws Exception {
        long saved = fx.savedPlace(me, place("파일 삭제"));
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        String key = fx.storageKey(media);
        String photoId = JsonPath.read(add(saved, media).getContentAsString(), "$.id");

        assertThat(remove(saved, photoId).getStatus()).isEqualTo(204);

        assertThat(storage.deletedKeys).containsExactly(key);
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", media)).isZero();
    }

    @Test
    @DisplayName("삭제: 저장소 파일 삭제가 실패해도 204, 연결은 지워지고 기록은 남아 정리 스케줄러(#307)가 다시 지움")
    void storageFailureDoesNotFailDelete() throws Exception {
        long saved = fx.savedPlace(me, place("파일 삭제 실패"));
        long media = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = JsonPath.read(add(saved, media).getContentAsString(), "$.id");
        storage.failDelete = true;

        assertThat(remove(saved, photoId).getStatus()).isEqualTo(204);

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", saved)).isZero();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", media)).isOne();
        assertThat(cleanup.findOrphanSavedPlaceMediaIds(OffsetDateTime.now().plusDays(1), 0, 1000)).contains(media);
    }

    @Test
    @DisplayName("바꾸기: 커밋 뒤 기존 파일 삭제가 실패해도 200, 기존 사진 기록이 남아 정리 스케줄러(#307) 대상이 됨 (#310 리뷰)")
    void replaceKeepsOldRecordWhenFileDeleteFails() throws Exception {
        long saved = fx.savedPlace(me, place("바꾸기 파일 실패"));
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = JsonPath.read(add(saved, oldMedia).getContentAsString(), "$.id");
        long newMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        storage.failDelete = true;

        assertThat(replace(saved, photoId, newMedia).getStatus()).isEqualTo(200);

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE id = ? AND media_id = ?",
                Long.parseLong(photoId), newMedia)).isOne();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isOne();
        assertThat(cleanup.findOrphanSavedPlaceMediaIds(OffsetDateTime.now().plusDays(1), 0, 1000))
                .contains(oldMedia).doesNotContain(newMedia);
    }

    @Test
    @DisplayName("바꾸기: 커밋된 뒤 기존 사진의 저장소 파일만 지우고, 연결은 새 사진을 가리킴")
    void replaceDeletesOldFileAfterCommit() throws Exception {
        long saved = fx.savedPlace(me, place("바꾸기"));
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String oldKey = fx.storageKey(oldMedia);
        String photoId = JsonPath.read(add(saved, oldMedia).getContentAsString(), "$.id");
        long newMedia = fx.media(me, MediaPurpose.SAVED_PLACE);

        assertThat(replace(saved, photoId, newMedia).getStatus()).isEqualTo(200);

        assertThat(storage.deletedKeys).containsExactly(oldKey);
        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE id = ? AND media_id = ?",
                Long.parseLong(photoId), newMedia)).isOne();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isZero();
    }

    @Test
    @DisplayName("바꾸기: 연결을 바꾼 뒤 기존 사진 삭제가 실패하면 모두 되돌아가 기존 사진 · 파일이 그대로 남음 (#310 리뷰)")
    void replaceRollsBackWhenOldPhotoDeleteFails() throws Exception {
        long saved = fx.savedPlace(me, place("바꾸기 실패"));
        long oldMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        String photoId = JsonPath.read(add(saved, oldMedia).getContentAsString(), "$.id");
        long newMedia = fx.media(me, MediaPurpose.SAVED_PLACE);
        willThrow(new BusinessException(MediaErrorCode.MEDIA_IN_USE)).given(mediaDelete).deleteSavedPlacePhoto(eq(me), anyLong());

        assertThat(replace(saved, photoId, newMedia).getStatus()).isEqualTo(409);

        assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE id = ? AND media_id = ?",
                Long.parseLong(photoId), oldMedia)).isOne();
        assertThat(fx.count("SELECT count(*) FROM media_files WHERE id = ?", oldMedia)).isOne();
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("동시 등록: 같은 저장 장소에 다른 사진 두 장을 동시에 올려도 매번 한 장만 201, 나머지 409 SAVED_PLACE_PHOTO_LIMIT")
    void concurrentAddToSameSavedPlace() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long saved = fx.savedPlace(me, place("동시 등록 " + round));
            long first = fx.media(me, MediaPurpose.SAVED_PLACE);
            long second = fx.media(me, MediaPurpose.SAVED_PLACE);

            List<MockHttpServletResponse> responses = concurrently(() -> add(saved, first), () -> add(saved, second));

            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(201, 409);
            assertThat(responses).filteredOn(r -> r.getStatus() == 409)
                    .allSatisfy(r -> assertThat(r.getContentAsString()).contains("SAVED_PLACE_PHOTO_LIMIT"));
            assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE saved_place_id = ?", saved)).isOne();
        }
    }

    @Test
    @DisplayName("동시 등록: 같은 사진을 두 저장 장소에 동시에 붙여도 매번 한 곳만 201, 나머지 409 PHOTO_ALREADY_ATTACHED")
    void concurrentAddSameMedia() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long savedA = fx.savedPlace(me, place("같은 사진 A " + round));
            long savedB = fx.savedPlace(me, place("같은 사진 B " + round));
            long media = fx.media(me, MediaPurpose.SAVED_PLACE);

            List<MockHttpServletResponse> responses = concurrently(() -> add(savedA, media), () -> add(savedB, media));

            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(201, 409);
            assertThat(responses).filteredOn(r -> r.getStatus() == 409)
                    .allSatisfy(r -> assertThat(r.getContentAsString()).contains("PHOTO_ALREADY_ATTACHED"));
            assertThat(fx.count("SELECT count(*) FROM saved_place_photos WHERE media_id = ?", media)).isOne();
        }
    }

    private long place(String name) {
        long id = fx.systemPlace(name);
        places.add(id);
        return id;
    }

    private MockHttpServletResponse add(long savedPlaceId, long mediaId) throws Exception {
        return mvc.perform(post("/api/v1/saved-places/" + savedPlaceId + "/photos").servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":" + mediaId + "}"))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse replace(long savedPlaceId, String photoId, long mediaId) throws Exception {
        return mvc.perform(put("/api/v1/saved-places/" + savedPlaceId + "/photos/" + photoId).servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(me)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mediaId\":" + mediaId + "}"))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse remove(long savedPlaceId, String photoId) throws Exception {
        return mvc.perform(delete("/api/v1/saved-places/" + savedPlaceId + "/photos/" + photoId).servletPath("/api/v1")
                        .with(csrf()).with(authentication(member(me))))
                .andReturn().getResponse();
    }

    /** 두 요청을 같은 순간에 보냄 */
    @SafeVarargs
    private static List<MockHttpServletResponse> concurrently(Callable<MockHttpServletResponse>... calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (Callable<MockHttpServletResponse> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                responses.add(future.get());
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }
}
