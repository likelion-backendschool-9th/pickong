package com.pickong.savedplace.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.savedplace.application.dto.SavedPlacePhotoResult;
import com.pickong.savedplace.application.port.in.SavedPlacePhotoUseCase;
import com.pickong.savedplace.application.port.out.SavedPlacePhotoPort;
import com.pickong.savedplace.domain.SavedPlaceErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 저장 장소 개인 사진 등록 (#292) · 삭제 (#293) · 바꾸기. 사진 파일은 media 모듈이 관리하고, 여기서는 저장 장소와 연결을 다룹니다. */
@Service
public class SavedPlacePhotoService implements SavedPlacePhotoUseCase {

    /**
     * 저장 장소 하나에 붙일 수 있는 사진 수. 지금은 1장입니다.
     * 테이블(saved_place_photos)은 순서(position)를 두어 여러 장을 담을 수 있으므로, 추후 여러 장으로 늘릴 때는 이 값만 바꾸면 됩니다.
     * (여러 장을 한 번에 올리는 API는 보류, #301)
     */
    public static final int MAX_PHOTOS_PER_SAVED_PLACE = 1;

    private final SavedPlacePhotoPort photos;
    private final MediaAttachmentUseCase mediaAttachment;
    private final MediaDownloadUseCase mediaDownload;
    private final MediaDeleteUseCase mediaDelete;
    private final Clock clock;

    public SavedPlacePhotoService(SavedPlacePhotoPort photos, MediaAttachmentUseCase mediaAttachment,
                                  MediaDownloadUseCase mediaDownload, MediaDeleteUseCase mediaDelete, Clock clock) {
        this.photos = photos;
        this.mediaAttachment = mediaAttachment;
        this.mediaDownload = mediaDownload;
        this.mediaDelete = mediaDelete;
        this.clock = clock;
    }

    /**
     * 1. 내 저장 장소 잠그기(404) → 2. 사진 확인 · 잠그기(media) → 3. 장수 확인(409) → 4. 이미 붙은 사진인지(409) → 5. 연결 → 6. 서명된 주소
     * 저장 장소와 사진 행을 모두 잠근 채 확인하고 연결하므로, 같은 장소 · 같은 사진으로 동시에 들어온 요청은 뒤 요청이 기다렸다가 3 · 4에 걸립니다.
     */
    @Override
    @Transactional
    public SavedPlacePhotoResult addPhoto(long userId, long savedPlaceId, long mediaId) {
        if (!photos.lockMine(userId, savedPlaceId)) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        }
        String storageKey = mediaAttachment.ensureAttachableToSavedPlace(userId, mediaId);
        int count = photos.countPhotos(savedPlaceId);
        if (count >= MAX_PHOTOS_PER_SAVED_PLACE) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_LIMIT);
        }
        if (photos.isAttached(mediaId)) {
            throw new BusinessException(SavedPlaceErrorCode.PHOTO_ALREADY_ATTACHED);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        // 사진을 지우면(#293) 순서에 빈자리가 생길 수 있어, 지금은 개수를 다음 순서로 씁니다 (1장이라 항상 0)
        long id = photos.insert(savedPlaceId, mediaId, count, now);
        String url = mediaDownload.savedPlacePhotoUrls(List.of(storageKey)).get(storageKey);
        return new SavedPlacePhotoResult(id, storageKey, url, now);
    }

    /**
     * 1. 내 저장 장소 잠그기(404) → 2. 이 장소의 사진인지(404) → 3. 연결 삭제 → 4. 사진 기록 삭제 · 커밋 뒤 파일 삭제(media)
     * 연결이 media_files를 FK RESTRICT로 가리켜 연결을 먼저 지웁니다. 4가 실패하면 3도 함께 되돌아갑니다.
     */
    @Override
    @Transactional
    public void removePhoto(long userId, long savedPlaceId, long photoId) {
        if (!photos.lockMine(userId, savedPlaceId)) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        }
        long mediaId = photos.findMediaId(savedPlaceId, photoId)
                .orElseThrow(() -> new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_NOT_FOUND));
        photos.delete(photoId);
        mediaDelete.deleteSavedPlacePhoto(userId, mediaId);
    }

    /**
     * 1. 내 저장 장소 잠그기(404) → 2. 이 장소의 사진인지(404) → 3. 새 사진 확인 · 잠그기(media) → 4. 이미 붙은 사진인지(409)
     * → 5. 연결을 새 사진으로 바꾸기 → 6. 기존 사진 기록 삭제 · 커밋 뒤 파일 삭제(media) → 7. 서명된 주소
     * 한 트랜잭션이라 어느 단계가 실패해도 기존 연결 · 사진 기록 · 파일이 그대로 남습니다 (삭제 → 등록을 따로 부르면 등록 실패 때 기존 사진이 사라짐).
     * 5가 6보다 먼저여야 기존 사진이 FK RESTRICT · '사용 중' 확인에 걸리지 않습니다.
     */
    @Override
    @Transactional
    public SavedPlacePhotoResult replacePhoto(long userId, long savedPlaceId, long photoId, long mediaId) {
        if (!photos.lockMine(userId, savedPlaceId)) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        }
        long oldMediaId = photos.findMediaId(savedPlaceId, photoId)
                .orElseThrow(() -> new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_NOT_FOUND));
        String storageKey = mediaAttachment.ensureAttachableToSavedPlace(userId, mediaId);
        if (photos.isAttached(mediaId)) {
            throw new BusinessException(SavedPlaceErrorCode.PHOTO_ALREADY_ATTACHED);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        photos.replaceMedia(photoId, mediaId, now);
        mediaDelete.deleteSavedPlacePhoto(userId, oldMediaId);
        String url = mediaDownload.savedPlacePhotoUrls(List.of(storageKey)).get(storageKey);
        return new SavedPlacePhotoResult(photoId, storageKey, url, now);
    }
}
