package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.media.application.dto.PrivateMediaLink;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 비공개 사진의 서명된 주소: 비공개 저장소에 있고 확인이 끝난 사진만 (볼 권한은 부르는 모듈이 확인) */
class MediaDownloadServiceTest {

    private final MediaUploadServiceTest.FakeMediaPersistence persistence = new MediaUploadServiceTest.FakeMediaPersistence();
    private final MediaUploadServiceTest.FakeObjectStorage storage = new MediaUploadServiceTest.FakeObjectStorage();
    private final MediaDownloadService service = new MediaDownloadService(persistence, storage);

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
    @DisplayName("없는 사진 · 게시물(공개) 사진 · 확인 전 사진은 404 MEDIA_NOT_FOUND")
    void rejectsOthers() {
        long feed = media(MediaStatus.UPLOADED, MediaPurpose.FEED);
        long pending = media(MediaStatus.PENDING, MediaPurpose.MESSAGE);

        for (long id : new long[] {999L, feed, pending}) {
            assertThatThrownBy(() -> service.privateDownloadUrl(id))
                    .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        }
    }
}
