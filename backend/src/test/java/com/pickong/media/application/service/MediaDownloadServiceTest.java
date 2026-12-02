package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.media.application.dto.PrivateMediaLink;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 비공개 사진의 서명된 주소: 비공개 저장소에 있고 확인이 끝난 사진만 (볼 권한은 부르는 모듈이 확인) */
class MediaDownloadServiceTest {

    private final MediaUploadServiceTest.FakeMediaPersistence persistence = new MediaUploadServiceTest.FakeMediaPersistence();
    private final MediaUploadServiceTest.FakeObjectStorage storage = new MediaUploadServiceTest.FakeObjectStorage();
    // 2026-11-30T10:07:00Z. 게시물 사진은 30분 단위로 맞춰 10:00에 서명됨
    private static final Instant NOW = Instant.parse("2026-11-30T10:07:00Z");
    private final MediaDownloadService service =
            new MediaDownloadService(persistence, storage, Clock.fixed(NOW, ZoneOffset.UTC));

    private long media(MediaStatus status, MediaPurpose purpose) {
        return persistence.save(MediaFile.builder().userId(1L).status(status).purpose(purpose)
                .storageKey(purpose.keyPrefix() + "abc.webp").build()).getId();
    }

    @Test
    @DisplayName("확인이 끝난 채팅 사진: 그 파일의 서명된 주소와 유효 시간")
    void signsPrivatePhoto() {
        PrivateMediaLink link = service.privateDownloadUrl(media(MediaStatus.UPLOADED, MediaPurpose.MESSAGE));

        assertThat(link.url()).isEqualTo("https://private.example/messages/abc.webp?signed");
        assertThat(link.validFor()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    @DisplayName("없는 사진 · 공개 사진(관리자 장소) · 확인 전 사진은 404 MEDIA_NOT_FOUND")
    void rejectsOthers() {
        long place = media(MediaStatus.UPLOADED, MediaPurpose.ADMIN_PLACE_IMAGE);
        long pending = media(MediaStatus.PENDING, MediaPurpose.MESSAGE);

        for (long id : new long[] {999L, place, pending}) {
            assertThatThrownBy(() -> service.privateDownloadUrl(id))
                    .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("게시물 사진 여러 장: 30분 단위로 맞춘 시각(10:07 → 10:00)에 서명하고, 같은 key는 한 번만, 빈 목록은 빈 결과 (#231)")
    void feedPhotoUrls() {
        Map<String, String> urls = service.feedPhotoUrls(List.of("feeds/a.webp", "feeds/b.webp", "feeds/a.webp"));
        long tenOClock = Instant.parse("2026-11-30T10:00:00Z").getEpochSecond();

        assertThat(urls).containsOnly(
                Map.entry("feeds/a.webp", "https://private.example/feeds/a.webp?at=" + tenOClock),
                Map.entry("feeds/b.webp", "https://private.example/feeds/b.webp?at=" + tenOClock));
        assertThat(service.feedPhotoUrls(List.of())).isEmpty();
    }

    @Test
    @DisplayName("서명 시각: 30분 구간의 시작 (10:29:59 → 10:00, 10:30 → 10:30). 같은 구간이면 같은 주소, 받는 순간 30분 넘게 남음")
    void windowStart() {
        Duration window = MediaDownloadService.FEED_SIGNING_WINDOW;
        assertThat(MediaDownloadService.windowStart(Instant.parse("2026-11-30T10:00:00Z"), window)).isEqualTo("2026-11-30T10:00:00Z");
        assertThat(MediaDownloadService.windowStart(Instant.parse("2026-11-30T10:29:59.999Z"), window)).isEqualTo("2026-11-30T10:00:00Z");
        assertThat(MediaDownloadService.windowStart(Instant.parse("2026-11-30T10:30:00Z"), window)).isEqualTo("2026-11-30T10:30:00Z");
        // 게시물 사진 유효 시간 1시간: 구간 끝 직전에 받아도 30분 넘게 남음
        Instant justBeforeNext = Instant.parse("2026-11-30T10:29:59Z");
        Instant expires = MediaDownloadService.windowStart(justBeforeNext, window).plus(Duration.ofHours(1));
        assertThat(Duration.between(justBeforeNext, expires)).isGreaterThan(Duration.ofMinutes(30));
    }

    @Test
    @DisplayName("저장 장소 사진 (#292): 게시물 사진과 같은 30분 단위 서명, 저장 장소 용도로 서명, 같은 key는 한 번만")
    void savedPlacePhotoUrls() {
        Map<String, String> urls = service.savedPlacePhotoUrls(List.of("saved-places/a.webp", "saved-places/a.webp"));
        long tenOClock = Instant.parse("2026-11-30T10:00:00Z").getEpochSecond();

        assertThat(urls).containsOnly(Map.entry("saved-places/a.webp", "https://private.example/saved-places/a.webp?at=" + tenOClock));
        assertThat(service.savedPlacePhotoUrls(List.of())).isEmpty();
    }
}
