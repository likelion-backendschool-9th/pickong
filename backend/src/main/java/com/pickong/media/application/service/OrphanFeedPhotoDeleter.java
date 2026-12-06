package com.pickong.media.application.service;

import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 어느 게시물에도 붙지 않은 게시물 사진 한 장을 지웁니다 (#171). 사진마다 트랜잭션 하나라 정리 서비스와 다른 빈에 둡니다
 * (같은 클래스 안에서 부르면 @Transactional이 적용되지 않음).
 * <p>
 * 저장 장소 사진 정리({@link OrphanSavedPlacePhotoDeleter}, #307)와 같은 순서와 실패 정책을 따릅니다.
 * 저장소와 DB는 한 트랜잭션이 아니라서, <b>기록 없는 파일</b>보다 <b>파일 없는 기록</b>을 택합니다.
 * 정리 대상은 기록을 보고 고르므로 파일만 남으면 다시 찾을 수 없기 때문입니다.
 */
@Component
public class OrphanFeedPhotoDeleter {

    private final MediaPersistencePort mediaPersistencePort;
    private final MediaUsageQueryPort mediaUsageQueryPort;
    private final ObjectStoragePort objectStoragePort;

    public OrphanFeedPhotoDeleter(MediaPersistencePort mediaPersistencePort, MediaUsageQueryPort mediaUsageQueryPort,
                                  ObjectStoragePort objectStoragePort) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.mediaUsageQueryPort = mediaUsageQueryPort;
        this.objectStoragePort = objectStoragePort;
    }

    /**
     * 1. 사진 행을 잠그고 읽기 → 2. 그 사이 지워졌거나, 게시물 사진이 아니거나, 게시물에 붙었거나, 컬렉션 표지거나, 처리 대기 신고의 증거(#362)면 건너뜀 → 3. 저장소 파일 삭제 → 4. 기록 삭제
     * <ul>
     *   <li>저장소 삭제가 실패하면 예외로 트랜잭션이 롤백되어 기록이 남고, 다음 실행에서 다시 시도합니다.</li>
     *   <li>저장소 삭제 뒤 기록 삭제나 커밋이 실패하면 파일은 복구되지 않지만 기록이 남아 다음 실행 대상이 됩니다.
     *       저장소에 객체가 없어도 {@link ObjectStoragePort#deleteObject}는 성공으로 끝나므로(S3 호환) 그때 기록을 지워 맞춥니다.</li>
     *   <li>게시물 작성과 수정은 사진을 붙일 때 같은 행을 잠급니다(MediaAttachmentUseCase.ensureAttachable).
     *       그래서 삭제 중에 붙이려는 요청은 기다렸다가, 커밋되면 404 MEDIA_NOT_FOUND가 됩니다.</li>
     * </ul>
     *
     * @return 지웠으면 true, 더 이상 정리 대상이 아니어서 건너뛰었으면 false
     */
    @Transactional
    public boolean deleteIfOrphan(long mediaId) {
        MediaFile media = mediaPersistencePort.findByIdForUpdate(mediaId).orElse(null);
        if (media == null || media.getPurpose() != MediaPurpose.FEED || mediaUsageQueryPort.isAttachedToFeed(mediaId)
                || mediaUsageQueryPort.isCollectionCover(mediaId) || mediaUsageQueryPort.isPendingReportEvidence(mediaId)) {
            return false;
        }
        // 업로드를 시작하지 않은 기록은 파일 이름이 없을 수 있음 → 기록만 지움
        if (media.getStorageKey() != null) {
            objectStoragePort.deleteObject(media.getPurpose(), media.getStorageKey());
        }
        mediaPersistencePort.delete(media);
        return true;
    }
}
