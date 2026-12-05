package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 연결 없는 저장 장소 사진 한 장 삭제 (#307). 저장소 성공 뒤 DB 실패 · 없는 객체 재시도는
 * 통합 테스트의 {@code @Transactional}로는 커밋 실패를 흉내 내기 어려워 여기서 확인합니다.
 */
class OrphanSavedPlacePhotoDeleterTest {

    private final FailOnDeletePersistence persistence = new FailOnDeletePersistence();
    private final MediaUploadServiceTest.FakeObjectStorage storage = new MediaUploadServiceTest.FakeObjectStorage();
    private final Set<Long> attached = new HashSet<>();
    private final MediaUsageQueryPort usage = new MediaUsageQueryPort() {
        @Override
        public boolean isAttachedToFeed(long mediaId) {
            return false;
        }

        @Override
        public boolean isAttachedToSavedPlace(long mediaId) {
            return attached.contains(mediaId);
        }

        @Override
        public boolean isCollectionCover(long mediaId) {
            return false;
        }

        @Override
        public boolean isPendingReportEvidence(long mediaId) {
            return false;
        }
    };
    private final OrphanSavedPlacePhotoDeleter deleter = new OrphanSavedPlacePhotoDeleter(persistence, usage, storage);

    private long orphan() {
        String key = MediaPurpose.SAVED_PLACE.keyPrefix() + "orphan.webp";
        storage.put(key, 10, "image/webp");
        return persistence.save(MediaFile.builder().userId(1L).status(MediaStatus.UPLOADED).purpose(MediaPurpose.SAVED_PLACE)
                .storageKey(key).build()).getId();
    }

    @Test
    @DisplayName("저장소 파일 삭제 뒤 기록 삭제가 실패하면 예외를 내고 기록은 남김 (다음 실행이 다시 시도)")
    void keepsRecordWhenDbDeleteFailsAfterStorageDelete() {
        long id = orphan();
        String key = persistence.findById(id).orElseThrow().getStorageKey();
        persistence.failDelete = true;

        assertThatThrownBy(() -> deleter.deleteIfOrphan(id)).isInstanceOf(IllegalStateException.class);

        assertThat(persistence.findById(id)).isPresent();
        assertThat(storage.deletedKeys).containsExactly(key);
        assertThat(storage.findObject(MediaPurpose.SAVED_PLACE, key)).isEmpty();
    }

    @Test
    @DisplayName("저장소에 객체가 없어도 삭제를 마치고 기록을 지움 (이전 실행에서 파일만 지워진 경우)")
    void completesWhenStorageObjectAlreadyMissing() {
        long id = orphan();
        String key = persistence.findById(id).orElseThrow().getStorageKey();
        persistence.failDelete = true;
        assertThatThrownBy(() -> deleter.deleteIfOrphan(id)).isInstanceOf(IllegalStateException.class);

        persistence.failDelete = false;
        assertThat(deleter.deleteIfOrphan(id)).isTrue();

        assertThat(persistence.findById(id)).isEmpty();
        assertThat(storage.deletedKeys).containsExactly(key, key);
        assertThat(storage.findObject(MediaPurpose.SAVED_PLACE, key)).isEmpty();
    }

    @Test
    @DisplayName("저장 장소에 붙어 있으면 저장소 · 기록을 건드리지 않음")
    void skipsWhenAttached() {
        long id = orphan();
        attached.add(id);

        assertThat(deleter.deleteIfOrphan(id)).isFalse();
        assertThat(persistence.findById(id)).isPresent();
        assertThat(storage.deletedKeys).isEmpty();
    }

    /** 기록 삭제만 실패하게 해, 저장소 성공 → DB 실패를 흉내 냄 */
    private static final class FailOnDeletePersistence extends MediaUploadServiceTest.FakeMediaPersistence {
        boolean failDelete;

        @Override
        public void delete(MediaFile media) {
            if (failDelete) {
                throw new IllegalStateException("DB 삭제 실패 흉내");
            }
            super.delete(media);
        }
    }
}
