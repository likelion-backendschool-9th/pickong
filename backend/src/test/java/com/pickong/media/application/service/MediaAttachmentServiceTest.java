package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 게시물에 연결할 사진 확인 규칙 (소유자 → 상태 순서) */
class MediaAttachmentServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;

    private final MediaUploadServiceTest.FakeMediaPersistence persistence = new MediaUploadServiceTest.FakeMediaPersistence();
    private final MediaAttachmentService service = new MediaAttachmentService(persistence);

    private long media(long owner, MediaStatus status) {
        return persistence.save(MediaFile.builder().userId(owner).status(status).build()).getId();
    }

    private long media(long owner, MediaStatus status, MediaPurpose purpose) {
        return persistence.save(MediaFile.builder().userId(owner).status(status).purpose(purpose).build()).getId();
    }

    @Test
    void 채팅용_사진은_게시물에_붙일_수_없음_400() {
        long chat = media(ME, MediaStatus.UPLOADED, MediaPurpose.MESSAGE);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(chat)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
    }

    @Test
    void 메시지에는_내_채팅용_사진만_통과() {
        long chat = media(ME, MediaStatus.UPLOADED, MediaPurpose.MESSAGE);
        long feed = media(ME, MediaStatus.UPLOADED, MediaPurpose.FEED);

        assertThatCode(() -> service.ensureAttachableToMessage(ME, chat)).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.ensureAttachableToMessage(ME, feed))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
    }

    @Test
    void 메시지_사진도_남의_사진이면_용도와_관계없이_404_확인_전이면_400() {
        long others = media(OTHER, MediaStatus.UPLOADED, MediaPurpose.FEED);
        long pending = media(ME, MediaStatus.PENDING, MediaPurpose.MESSAGE);

        assertThatThrownBy(() -> service.ensureAttachableToMessage(ME, others))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThatThrownBy(() -> service.ensureAttachableToMessage(ME, pending))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
    }

    @Test
    void 내_사진이고_확인이_끝났으면_통과() {
        long uploaded = media(ME, MediaStatus.UPLOADED);
        long processed = media(ME, MediaStatus.PROCESSED);

        assertThatCode(() -> service.ensureAttachable(ME, List.of(uploaded, processed))).doesNotThrowAnyException();
    }

    @Test
    void 빈_목록은_조회없이_통과() {
        assertThatCode(() -> service.ensureAttachable(ME, List.of())).doesNotThrowAnyException();
    }

    @Test
    void 없는_사진이_하나라도_있으면_404() {
        long uploaded = media(ME, MediaStatus.UPLOADED);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(uploaded, 999L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    @Test
    void 남의_사진은_상태와_관계없이_404() {
        // 남의 실패한 사진도 409가 아니라 404여야 남의 사진의 상태가 드러나지 않음
        long othersFailed = media(OTHER, MediaStatus.FAILED);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(othersFailed)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    @Test
    void 내_확인_전_사진과_남의_사진을_같이_보내도_404() {
        // 내 PENDING 사진(id가 더 작아 먼저 검사됨)의 400이 먼저 나가면 남의 사진 id가 있다는 게 드러남
        long minePending = media(ME, MediaStatus.PENDING);
        long othersUploaded = media(OTHER, MediaStatus.UPLOADED);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(minePending, othersUploaded)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    @Test
    void 내_실패한_사진과_남의_사진을_같이_보내도_404() {
        // 내 FAILED 사진의 409가 먼저 나가도 같은 이유로 남의 사진 id가 드러남
        long mineFailed = media(ME, MediaStatus.FAILED);
        long othersPending = media(OTHER, MediaStatus.PENDING);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(mineFailed, othersPending)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    @Test
    void 업로드_확인_전이면_400() {
        long pending = media(ME, MediaStatus.PENDING);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(pending)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
    }

    @Test
    void 실패한_사진이면_409() {
        long failed = media(ME, MediaStatus.FAILED);

        assertThatThrownBy(() -> service.ensureAttachable(ME, List.of(failed)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_UPLOAD_FAILED);
    }

    @Test
    void 저장_장소에는_내_저장_장소용_사진만_통과하고_storage_key를_돌려줌() {
        long savedPlace = persistence.save(MediaFile.builder().userId(ME).status(MediaStatus.UPLOADED)
                .purpose(MediaPurpose.SAVED_PLACE).storageKey("saved-places/a.webp").build()).getId();
        long feed = media(ME, MediaStatus.UPLOADED, MediaPurpose.FEED);
        long chat = media(ME, MediaStatus.UPLOADED, MediaPurpose.MESSAGE);

        assertThat(service.ensureAttachableToSavedPlace(ME, savedPlace)).isEqualTo("saved-places/a.webp");
        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, feed))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, chat))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
    }

    @Test
    void 프로필에는_내_프로필_사진만_통과하고_공개_주소를_돌려줌() {
        long profile = persistence.save(MediaFile.builder().userId(ME).status(MediaStatus.UPLOADED)
                .purpose(MediaPurpose.PROFILE_IMAGE).storageKey("profiles/a.webp").url("https://pub.example/profiles/a.webp").build()).getId();
        long others = media(OTHER, MediaStatus.UPLOADED, MediaPurpose.PROFILE_IMAGE);
        long group = media(ME, MediaStatus.UPLOADED, MediaPurpose.GROUP_IMAGE);
        long pending = media(ME, MediaStatus.PENDING, MediaPurpose.PROFILE_IMAGE);

        assertThat(service.ensureAttachableToProfileImage(ME, profile)).isEqualTo("https://pub.example/profiles/a.webp");
        assertThatThrownBy(() -> service.ensureAttachableToProfileImage(ME, others))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThatThrownBy(() -> service.ensureAttachableToProfileImage(ME, group))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        assertThatThrownBy(() -> service.ensureAttachableToProfileImage(ME, pending))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
    }

    @Test
    void 저장_장소_사진도_남의_사진은_404_확인_전은_400_실패는_409() {
        long others = media(OTHER, MediaStatus.UPLOADED, MediaPurpose.SAVED_PLACE);
        long pending = media(ME, MediaStatus.PENDING, MediaPurpose.SAVED_PLACE);
        long failed = media(ME, MediaStatus.FAILED, MediaPurpose.SAVED_PLACE);

        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, others))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, 9_999L))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, pending))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
        assertThatThrownBy(() -> service.ensureAttachableToSavedPlace(ME, failed))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_UPLOAD_FAILED);
    }
}
