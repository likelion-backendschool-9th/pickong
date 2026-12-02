package com.pickong.savedplace.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.BDDMockito.willThrow;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import com.pickong.savedplace.application.port.out.SavedPlacePhotoPort;
import com.pickong.savedplace.domain.SavedPlaceErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 저장 장소 사진 등록 (#292) · 삭제 (#293) · 바꾸기의 확인 순서. 실제 SQL · 잠금은 SavedPlacePhotoIntegrationTest */
@ExtendWith(MockitoExtension.class)
class SavedPlacePhotoServiceTest {

    private static final long ME = 1L;
    private static final long SAVED_PLACE = 10L;
    private static final long MEDIA = 100L;
    private static final String KEY = "saved-places/a.webp";
    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    @Mock
    SavedPlacePhotoPort photos;

    @Mock
    MediaAttachmentUseCase mediaAttachment;

    @Mock
    MediaDownloadUseCase mediaDownload;

    @Mock
    MediaDeleteUseCase mediaDelete;

    private SavedPlacePhotoService service;

    @BeforeEach
    void setUp() {
        service = new SavedPlacePhotoService(photos, mediaAttachment, mediaDownload, mediaDelete, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("등록: 저장 장소 잠금 → 사진 확인 → 장수 → 중복 → 순서 0으로 연결, 서명된 주소를 돌려줌")
    void addPhoto() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(mediaAttachment.ensureAttachableToSavedPlace(ME, MEDIA)).willReturn(KEY);
        given(photos.countPhotos(SAVED_PLACE)).willReturn(0);
        given(photos.isAttached(MEDIA)).willReturn(false);
        given(photos.insert(eq(SAVED_PLACE), eq(MEDIA), eq(0), any())).willReturn(7L);
        given(mediaDownload.savedPlacePhotoUrls(List.of(KEY))).willReturn(Map.of(KEY, "https://signed/a"));

        SavedPlacePhotoResult result = service.addPhoto(ME, SAVED_PLACE, MEDIA);

        assertThat(result.id()).isEqualTo(7L);
        assertThat(result.url()).isEqualTo("https://signed/a");
        assertThat(result.createdAt()).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        InOrder order = inOrder(photos, mediaAttachment);
        order.verify(photos).lockMine(ME, SAVED_PLACE);
        order.verify(mediaAttachment).ensureAttachableToSavedPlace(ME, MEDIA);
        order.verify(photos).insert(eq(SAVED_PLACE), eq(MEDIA), eq(0), any());
    }

    @Test
    @DisplayName("등록: 없거나 남의 저장 장소면 404이고 사진은 확인하지도 않음")
    void addToOthersSavedPlace() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(false);

        assertThatThrownBy(() -> service.addPhoto(ME, SAVED_PLACE, MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        verifyNoInteractions(mediaAttachment, mediaDownload);
        verify(photos, never()).insert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    @DisplayName("등록: 이미 1장 있으면 409 SAVED_PLACE_PHOTO_LIMIT (지금은 장소당 1장)")
    void addOverLimit() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(mediaAttachment.ensureAttachableToSavedPlace(ME, MEDIA)).willReturn(KEY);
        given(photos.countPhotos(SAVED_PLACE)).willReturn(SavedPlacePhotoService.MAX_PHOTOS_PER_SAVED_PLACE);

        assertThatThrownBy(() -> service.addPhoto(ME, SAVED_PLACE, MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_LIMIT);
        verify(photos, never()).insert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    @DisplayName("등록: 이미 다른 저장 장소에 붙은 사진이면 409 PHOTO_ALREADY_ATTACHED")
    void addAttachedMedia() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(mediaAttachment.ensureAttachableToSavedPlace(ME, MEDIA)).willReturn(KEY);
        given(photos.countPhotos(SAVED_PLACE)).willReturn(0);
        given(photos.isAttached(MEDIA)).willReturn(true);

        assertThatThrownBy(() -> service.addPhoto(ME, SAVED_PLACE, MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.PHOTO_ALREADY_ATTACHED);
        verify(photos, never()).insert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    @DisplayName("삭제: 저장 장소 잠금 → 이 장소의 사진인지 → 연결 삭제 → 사진 기록 삭제 순서 (FK RESTRICT)")
    void removePhoto() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, 7L)).willReturn(Optional.of(MEDIA));

        service.removePhoto(ME, SAVED_PLACE, 7L);

        InOrder order = inOrder(photos, mediaDelete);
        order.verify(photos).lockMine(ME, SAVED_PLACE);
        order.verify(photos).delete(7L);
        order.verify(mediaDelete).deleteSavedPlacePhoto(ME, MEDIA);
    }

    @Test
    @DisplayName("삭제: 남의 저장 장소 404 SAVED_PLACE_NOT_FOUND, 이 장소의 사진이 아니면 404 SAVED_PLACE_PHOTO_NOT_FOUND")
    void removeGuards() {
        given(photos.lockMine(ME, 99L)).willReturn(false);
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, 8L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.removePhoto(ME, 99L, 7L))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        assertThatThrownBy(() -> service.removePhoto(ME, SAVED_PLACE, 8L))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_NOT_FOUND);
        verify(photos, never()).delete(anyLong());
        verifyNoInteractions(mediaDelete);
    }

    // ── 바꾸기 ─────────────────────────────────────────────

    private static final long PHOTO = 7L;
    private static final long NEW_MEDIA = 200L;
    private static final String NEW_KEY = "saved-places/b.webp";

    @Test
    @DisplayName("바꾸기: 잠금 → 이 장소의 사진 → 새 사진 확인 → 중복 → 연결 바꾸기 → 기존 사진 삭제 순서, 같은 사진 id에 새 주소")
    void replacePhoto() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, PHOTO)).willReturn(Optional.of(MEDIA));
        given(mediaAttachment.ensureAttachableToSavedPlace(ME, NEW_MEDIA)).willReturn(NEW_KEY);
        given(photos.isAttached(NEW_MEDIA)).willReturn(false);
        given(mediaDownload.savedPlacePhotoUrls(List.of(NEW_KEY))).willReturn(Map.of(NEW_KEY, "https://signed/b"));

        SavedPlacePhotoResult result = service.replacePhoto(ME, SAVED_PLACE, PHOTO, NEW_MEDIA);

        assertThat(result.id()).isEqualTo(PHOTO);
        assertThat(result.url()).isEqualTo("https://signed/b");
        assertThat(result.createdAt()).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        InOrder order = inOrder(photos, mediaAttachment, mediaDelete);
        order.verify(photos).lockMine(ME, SAVED_PLACE);
        order.verify(photos).findMediaId(SAVED_PLACE, PHOTO);
        order.verify(mediaAttachment).ensureAttachableToSavedPlace(ME, NEW_MEDIA);
        order.verify(photos).replaceMedia(eq(PHOTO), eq(NEW_MEDIA), any());
        order.verify(mediaDelete).deleteSavedPlacePhoto(ME, MEDIA);
        verify(photos, never()).delete(anyLong());
        verify(photos, never()).insert(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    @DisplayName("바꾸기: 남의 저장 장소 404, 이 장소의 사진이 아니면 404이고 새 사진은 확인하지도 않음")
    void replaceGuards() {
        given(photos.lockMine(ME, 99L)).willReturn(false);
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, 8L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.replacePhoto(ME, 99L, PHOTO, NEW_MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        assertThatThrownBy(() -> service.replacePhoto(ME, SAVED_PLACE, 8L, NEW_MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_NOT_FOUND);
        verifyNoInteractions(mediaAttachment, mediaDelete);
        verify(photos, never()).replaceMedia(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("바꾸기: 새 사진 확인이 실패하면 연결도 기존 사진도 건드리지 않음")
    void replaceWithInvalidMedia() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, PHOTO)).willReturn(Optional.of(MEDIA));
        willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT))
                .given(mediaAttachment).ensureAttachableToSavedPlace(ME, NEW_MEDIA);

        assertThatThrownBy(() -> service.replacePhoto(ME, SAVED_PLACE, PHOTO, NEW_MEDIA)).isInstanceOf(BusinessException.class);
        verify(photos, never()).replaceMedia(anyLong(), anyLong(), any());
        verifyNoInteractions(mediaDelete);
    }

    @Test
    @DisplayName("바꾸기: 이미 어딘가에 붙은 사진(지금 사진 포함)이면 409 PHOTO_ALREADY_ATTACHED")
    void replaceWithAttachedMedia() {
        given(photos.lockMine(ME, SAVED_PLACE)).willReturn(true);
        given(photos.findMediaId(SAVED_PLACE, PHOTO)).willReturn(Optional.of(MEDIA));
        given(mediaAttachment.ensureAttachableToSavedPlace(ME, NEW_MEDIA)).willReturn(NEW_KEY);
        given(photos.isAttached(NEW_MEDIA)).willReturn(true);

        assertThatThrownBy(() -> service.replacePhoto(ME, SAVED_PLACE, PHOTO, NEW_MEDIA))
                .extracting("errorCode").isEqualTo(SavedPlaceErrorCode.PHOTO_ALREADY_ATTACHED);
        verify(photos, never()).replaceMedia(anyLong(), anyLong(), any());
        verifyNoInteractions(mediaDelete);
    }
}
