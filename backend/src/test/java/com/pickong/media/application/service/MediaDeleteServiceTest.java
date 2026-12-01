package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 사진 삭제 흐름을 메모리 가짜로 확인함 (#172). 실제 DB · FK는 MediaDeleteIntegrationTest */
class MediaDeleteServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;

    private final MediaUploadServiceTest.FakeMediaPersistence persistence = new MediaUploadServiceTest.FakeMediaPersistence();
    private final MediaUploadServiceTest.FakeObjectStorage storage = new MediaUploadServiceTest.FakeObjectStorage();
    private final Set<Long> attached = new HashSet<>();
    private final MediaDeleteService service = new MediaDeleteService(persistence, new MediaUsageQueryPort() {
        @Override
        public boolean isAttachedToFeed(long mediaId) {
            return attached.contains(mediaId);
        }

        @Override
        public boolean isAttachedToSavedPlace(long mediaId) {
            return attached.contains(mediaId);
        }
    }, storage);

    private long media(long owner, MediaStatus status, MediaPurpose purpose) {
        return persistence.save(MediaFile.builder().userId(owner).status(status).purpose(purpose)
                .storageKey(purpose.keyPrefix() + owner + "-" + status + ".webp").build()).getId();
    }

    @Test
    @DisplayName("게시물에 안 붙은 내 사진: 기록과 저장소 파일을 지움 (업로드 중 · 실패한 사진도)")
    void deletesOwnUnusedPhoto() {
        for (MediaStatus status : MediaStatus.values()) {
            long id = media(ME, status, MediaPurpose.FEED);
            String key = persistence.findById(id).orElseThrow().getStorageKey();

            service.delete(ME, id);

            assertThat(persistence.findById(id)).isEmpty();
            assertThat(storage.deletedKeys).contains(key);
        }
    }

    @Test
    @DisplayName("남의 사진 · 없는 사진은 404 MEDIA_NOT_FOUND, 아무것도 지우지 않음")
    void othersOrMissing() {
        long others = media(OTHER, MediaStatus.UPLOADED, MediaPurpose.FEED);

        assertThatThrownBy(() -> service.delete(ME, others)).extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThatThrownBy(() -> service.delete(ME, 9_999L)).extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThat(persistence.findById(others)).isPresent();
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("게시물에 붙은 사진은 409 MEDIA_IN_USE, 채팅 사진은 400 MEDIA_PURPOSE_MISMATCH (이번 범위는 게시물 사진만)")
    void attachedOrOtherPurpose() {
        long used = media(ME, MediaStatus.UPLOADED, MediaPurpose.FEED);
        attached.add(used);
        long chat = media(ME, MediaStatus.UPLOADED, MediaPurpose.MESSAGE);

        assertThatThrownBy(() -> service.delete(ME, used)).extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_IN_USE);
        assertThatThrownBy(() -> service.delete(ME, chat)).extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        assertThat(persistence.findById(used)).isPresent();
        assertThat(persistence.findById(chat)).isPresent();
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("저장소 파일 삭제가 실패해도 기록은 지우고 오류를 밖으로 내지 않음 (남은 파일은 정리 스케줄러 대상)")
    void storageFailureDoesNotFailDelete() {
        long id = media(ME, MediaStatus.UPLOADED, MediaPurpose.FEED);
        storage.failDelete = true;

        service.delete(ME, id);

        assertThat(persistence.findById(id)).isEmpty();
    }
}
