package com.pickong.savedplace.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceInfo;
import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 저장 장소 조회 결과의 내 사진 서명 (#292) */
class SavedPlacePhotoUrlsTest {

    private final MediaDownloadUseCase mediaDownload = mock(MediaDownloadUseCase.class);
    private final SavedPlacePhotoUrls photoUrls = new SavedPlacePhotoUrls(mediaDownload);

    @Test
    @DisplayName("사진이 있는 결과만 한 번에 서명하고, 사진이 없는 결과는 photo=null 그대로")
    void signsOnlyPhotos() {
        SavedPlaceResult withPhoto = result(1L, new SavedPlacePhotoResult(5L, "saved-places/a.webp", null, OffsetDateTime.now()));
        SavedPlaceResult withoutPhoto = result(2L, null);
        given(mediaDownload.savedPlacePhotoUrls(List.of("saved-places/a.webp")))
                .willReturn(Map.of("saved-places/a.webp", "https://signed/a"));

        List<SavedPlaceResult> signed = photoUrls.sign(List.of(withPhoto, withoutPhoto));

        assertThat(signed.get(0).photo().url()).isEqualTo("https://signed/a");
        assertThat(signed.get(0).photo().id()).isEqualTo(5L);
        assertThat(signed.get(1).photo()).isNull();
        verify(mediaDownload).savedPlacePhotoUrls(List.of("saved-places/a.webp"));
    }

    @Test
    @DisplayName("사진이 하나도 없거나 결과가 비어 있으면 media를 부르지 않음")
    void noPhotosNoSigning() {
        assertThat(photoUrls.sign(List.of(result(1L, null)))).hasSize(1);
        assertThat(photoUrls.sign(List.<SavedPlaceResult>of())).isEmpty();
        assertThat(photoUrls.sign(Optional.<SavedPlaceResult>empty())).isEmpty();
        verifyNoInteractions(mediaDownload);
    }

    @Test
    @DisplayName("한 건(장소 상세)도 같은 방식으로 서명")
    void signsSingle() {
        given(mediaDownload.savedPlacePhotoUrls(anyCollection())).willReturn(Map.of("k", "https://signed/k"));

        Optional<SavedPlaceResult> signed = photoUrls.sign(Optional.of(result(1L, new SavedPlacePhotoResult(5L, "k", null, null))));

        assertThat(signed.orElseThrow().photo().url()).isEqualTo("https://signed/k");
    }

    private static SavedPlaceResult result(long id, SavedPlacePhotoResult photo) {
        SavedPlaceInfo place = new SavedPlaceInfo(UUID.randomUUID(), "장소", null, null, 37.5, 127.0, "CAFE", "SYSTEM", "PUBLIC",
                null, null, null);
        return new SavedPlaceResult(id, place, "WANT_TO_GO", null, "SEARCH", null, null, OffsetDateTime.now(), photo, List.of());
    }
}
