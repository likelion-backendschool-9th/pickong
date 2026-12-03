package com.pickong.media.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class MediaDeleteService implements MediaDeleteUseCase {

    private static final Logger log = LoggerFactory.getLogger(MediaDeleteService.class);

    private final MediaPersistencePort mediaPersistencePort;
    private final MediaUsageQueryPort mediaUsageQueryPort;
    private final ObjectStoragePort objectStoragePort;
    private final OrphanSavedPlacePhotoDeleter orphanSavedPlacePhotoDeleter;

    public MediaDeleteService(MediaPersistencePort mediaPersistencePort, MediaUsageQueryPort mediaUsageQueryPort,
            ObjectStoragePort objectStoragePort, OrphanSavedPlacePhotoDeleter orphanSavedPlacePhotoDeleter) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.mediaUsageQueryPort = mediaUsageQueryPort;
        this.objectStoragePort = objectStoragePort;
        this.orphanSavedPlacePhotoDeleter = orphanSavedPlacePhotoDeleter;
    }

    /**
     * 1. 사진 행을 잠그고 읽기 (확인하는 동안 다른 요청이 이 사진을 게시물에 붙이지 못하게. 게시물 연결도 같은 행을 잠금)
     * → 2. 없거나 남의 사진이면 404 → 3. 게시물 사진이 아니면 400 → 4. 게시물에 붙어 있으면 409
     * → 5. 기록 삭제 → 6. 커밋된 뒤에 저장소 파일 삭제
     * 6번을 커밋 뒤에 하는 이유: 파일을 먼저 지웠는데 DB가 롤백되면 기록은 남고 파일만 사라짐
     */
    @Override
    @Transactional
    public void delete(Long userId, Long mediaId) {
        MediaFile media = lockOwned(userId, mediaId, MediaPurpose.FEED);
        if (mediaUsageQueryPort.isAttachedToFeed(mediaId)) {
            throw new BusinessException(MediaErrorCode.MEDIA_IN_USE);
        }
        // 처리 대기 신고의 증거 사진은 지우지 않음 (#362). 응답이 달라지면 신고된 사실이 드러나므로 일반 사진처럼
        // 204로 답하고 다시 요청하면 404가 되게 지운 시각만 남김. 기록 · 파일은 신고가 처리된 뒤 정리 스케줄러가 지움
        if (mediaUsageQueryPort.isPendingReportEvidence(mediaId)) {
            media.markOwnerDeleted(OffsetDateTime.now(ZoneOffset.UTC));
            mediaPersistencePort.save(media);
            return;
        }
        deleteRecordThenFile(media);
    }

    /**
     * 저장 장소 사진 (#293 · 바꾸기). 1. 잠그고 읽기 → 2. 404 · 400 → 3. 아직 붙어 있으면 409 → 4. 커밋된 뒤 정리 삭제 예약
     * savedplace가 연결을 먼저 지우거나 바꾸고 같은 트랜잭션에서 부르므로 보통은 붙어 있지 않음 (붙어 있으면 FK RESTRICT보다 먼저 409로 막음)
     * <p>
     * 게시물 사진과 달리 이 트랜잭션에서는 기록을 지우지 않습니다. 기록을 먼저 지우고 커밋 뒤 파일 삭제가 실패하면
     * 기록 없는 파일이 남아 정리 스케줄러(#307, 기록을 보고 고름)도 찾지 못하기 때문입니다.
     * 그래서 커밋 뒤 정리 스케줄러와 같은 {@link OrphanSavedPlacePhotoDeleter}로 <b>파일 먼저 → 기록</b> 순서로 바로 지우고,
     * 파일 삭제가 실패하면 기록이 연결 없는 사진으로 남아 다음 정리 실행이 다시 지웁니다.
     */
    @Override
    @Transactional
    public void deleteSavedPlacePhoto(Long userId, Long mediaId) {
        lockOwned(userId, mediaId, MediaPurpose.SAVED_PLACE);
        if (mediaUsageQueryPort.isAttachedToSavedPlace(mediaId)) {
            throw new BusinessException(MediaErrorCode.MEDIA_IN_USE);
        }
        afterCommit(() -> deleteOrphanQuietly(mediaId));
    }

    /** 사진 행을 잠그고 읽어 소유자(404) · 용도(400)를 확인함 */
    private MediaFile lockOwned(Long userId, Long mediaId, MediaPurpose purpose) {
        MediaFile media = mediaPersistencePort.findByIdForUpdate(mediaId)
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        media.ensureOwnedBy(userId);
        if (media.getPurpose() != purpose) {
            throw new BusinessException(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        }
        return media;
    }

    private void deleteRecordThenFile(MediaFile media) {
        mediaPersistencePort.delete(media);
        afterCommit(() -> deleteFileQuietly(media));
    }

    // 트랜잭션 안이면 커밋된 뒤에, 아니면(단위 테스트 등) 바로 실행
    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /** 저장소 · DB 오류가 나도 이미 커밋된 요청의 응답을 바꾸지 않음. 기록이 남아 있으므로 정리 스케줄러(#307)가 다시 지움 */
    private void deleteOrphanQuietly(long mediaId) {
        try {
            orphanSavedPlacePhotoDeleter.deleteIfOrphanAfterCommit(mediaId);
        } catch (RuntimeException e) {
            log.warn("저장 장소 사진 정리 실패, 기록이 남아 정리 스케줄러가 다시 지움 mediaId={}", mediaId, e);
        }
    }

    /** 저장소 오류(네트워크, 권한)가 나도 이미 끝난 삭제 응답을 바꾸지 않음. 남은 파일은 정리 스케줄러(#171)가 지움 */
    private void deleteFileQuietly(MediaFile media) {
        try {
            objectStoragePort.deleteObject(media.getPurpose(), media.getStorageKey());
        } catch (RuntimeException e) {
            log.warn("사진 기록은 지웠지만 저장소 파일 삭제 실패, 정리 스케줄러 대상 mediaId={} key={}",
                    media.getId(), media.getStorageKey(), e);
        }
    }
}
