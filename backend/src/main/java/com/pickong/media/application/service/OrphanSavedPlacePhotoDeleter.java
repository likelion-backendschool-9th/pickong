package com.pickong.media.application.service;

import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 연결 없는 저장 장소 사진 한 장을 지웁니다 (#307). 사진마다 트랜잭션 하나라 정리 서비스와 다른 빈에 둡니다
 * (같은 클래스 안에서 부르면 @Transactional이 적용되지 않음).
 * 정리 스케줄러와, 저장 장소 사진 삭제 · 바꾸기가 커밋된 뒤(MediaDeleteService.deleteSavedPlacePhoto)에 씁니다.
 */
@Component
public class OrphanSavedPlacePhotoDeleter {

    private final MediaPersistencePort mediaPersistencePort;
    private final MediaUsageQueryPort mediaUsageQueryPort;
    private final ObjectStoragePort objectStoragePort;

    public OrphanSavedPlacePhotoDeleter(MediaPersistencePort mediaPersistencePort, MediaUsageQueryPort mediaUsageQueryPort,
                                        ObjectStoragePort objectStoragePort) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.mediaUsageQueryPort = mediaUsageQueryPort;
        this.objectStoragePort = objectStoragePort;
    }

    /**
     * 1. 사진 행을 잠그고 읽기 → 2. 그 사이 지워졌거나 · 저장 장소 사진이 아니거나 · 연결됐으면 건너뜀 → 3. 저장소 파일 삭제 → 4. 기록 삭제
     * <p>
     * 사진 삭제 API(MediaDeleteService)와 달리 <b>파일을 먼저</b> 지웁니다. 파일 삭제가 실패하면 예외로 트랜잭션이 롤백되어 기록이 남고,
     * 다음 실행에서 다시 시도합니다. 연결이 없는 사진이라 먼저 지워도 깨지는 화면이 없고, 행을 잠근 채 확인해 같은 사진을 동시에
     * 붙이려는 요청은 기다렸다가 없는 사진(404)이 됩니다. 파일만 지워지고 기록 삭제가 실패하면 다음 실행이 없는 파일을 다시 지웁니다(무해).
     *
     *
     * @return 지웠으면 true, 더 이상 정리 대상이 아니어서 건너뛰었으면 false
     */
    @Transactional
    public boolean deleteIfOrphan(long mediaId) {
        return delete(mediaId);
    }

    /**
     * {@link #deleteIfOrphan}과 같고, 저장 장소 사진 삭제 · 바꾸기가 커밋된 뒤(afterCommit 콜백)에 부릅니다.
     * 커밋 뒤 콜백에서는 앞 트랜잭션 자원이 아직 묶여 있어 그냥 부르면 끝난 트랜잭션에 참여해 반영되지 않으므로,
     * 항상 새 트랜잭션(REQUIRES_NEW)으로 돕니다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean deleteIfOrphanAfterCommit(long mediaId) {
        return delete(mediaId);
    }

    private boolean delete(long mediaId) {
        MediaFile media = mediaPersistencePort.findByIdForUpdate(mediaId).orElse(null);
        if (media == null || media.getPurpose() != MediaPurpose.SAVED_PLACE || mediaUsageQueryPort.isAttachedToSavedPlace(mediaId)) {
            return false;
        }
        if (media.getStorageKey() != null) {
            objectStoragePort.deleteObject(media.getPurpose(), media.getStorageKey());
        }
        mediaPersistencePort.delete(media);
        return true;
    }
}
