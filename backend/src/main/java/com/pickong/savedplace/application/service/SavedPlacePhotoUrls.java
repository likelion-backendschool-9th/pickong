package com.pickong.savedplace.application.service;

import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 저장 장소 조회 결과의 내 사진(storage key)을 볼 수 있는 서명된 주소로 바꿉니다 (#292).
 * 조회 · 수정 · 장소 상세가 같은 결과를 돌려주므로 한 곳에 둡니다. 한 응답의 사진은 한 번에 서명합니다(저장소 호출 없음).
 * 볼 권한은 부르는 쪽이 이미 확인한 결과(본인 저장 장소)만 넘깁니다.
 */
@Component
public class SavedPlacePhotoUrls {

    private final MediaDownloadUseCase mediaDownload;

    public SavedPlacePhotoUrls(MediaDownloadUseCase mediaDownload) {
        this.mediaDownload = mediaDownload;
    }

    public List<SavedPlaceResult> sign(List<SavedPlaceResult> results) {
        List<String> keys = results.stream()
                .map(SavedPlaceResult::photo)
                .filter(Objects::nonNull)
                .map(SavedPlacePhotoResult::storageKey)
                .toList();
        if (keys.isEmpty()) {
            return results;
        }
        Map<String, String> urls = mediaDownload.savedPlacePhotoUrls(keys);
        return results.stream()
                .map(r -> r.photo() == null ? r : r.withPhoto(r.photo().withUrl(urls.get(r.photo().storageKey()))))
                .toList();
    }

    public Optional<SavedPlaceResult> sign(Optional<SavedPlaceResult> result) {
        return result.map(r -> sign(List.of(r)).getFirst());
    }
}
