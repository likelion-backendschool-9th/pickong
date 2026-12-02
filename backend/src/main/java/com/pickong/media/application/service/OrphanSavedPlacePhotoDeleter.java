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
 * <p>
 * 저장소와 DB는 한 트랜잭션이 아니라서 어느 쪽이 먼저든 한쪽만 남는 경우가 있습니다. 이 클래스는
 * <b>기록 없는 파일</b>보다 <b>파일 없는 기록</b>을 택합니다. 정리 대상은 기록을 보고 고르므로, 파일이 먼저 남아 있으면
 * 스케줄러가 찾지 못합니다. 반대 방향(파일만 지워짐)은 아래 실패 정책으로 다음 실행에서 끝냅니다.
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
     * 게시물 사진 삭제 API와 달리 <b>파일을 먼저</b> 지웁니다.
     * <ul>
     *   <li>저장소 삭제가 실패하면 예외로 트랜잭션이 롤백되어 기록이 남고, 다음 실행에서 다시 시도합니다.</li>
     *   <li>저장소 삭제 뒤 기록 삭제 · 커밋이 실패하면 트랜잭션은 롤백되지만 저장소 파일은 복구되지 않습니다.
     *       기록은 남아 다음 실행 대상이 되고, 저장소에 객체가 없어도 {@link ObjectStoragePort#deleteObject}는
     *       성공으로 끝나므로(S3 호환) 그때 기록을 지워 맞춥니다.</li>
     *   <li>삭제 중에는 행을 잠가 같은 사진을 붙이려는 요청이 기다립니다. 커밋되면 등록은 404가 됩니다.
     *       기록 삭제 · 커밋이 실패한 뒤에는 기록이 다시 보이므로 붙일 수는 있습니다. 대상은 만든 지 유예 시간이
     *       지난 미연결 사진이고 이 실패는 드물어서, 지금 규모에서는 상태 플래그 · 삭제 큐 없이 이 위험을 감수합니다.
     *       그 사이 붙이면 깨진 주소가 될 수 있고, 연결되면 정리 대상에서 빠지므로 바꾸기로 교체해야 합니다.</li>
     * </ul>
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
