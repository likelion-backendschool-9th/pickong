package com.pickong.media.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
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

    public MediaDeleteService(MediaPersistencePort mediaPersistencePort, MediaUsageQueryPort mediaUsageQueryPort,
            ObjectStoragePort objectStoragePort) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.mediaUsageQueryPort = mediaUsageQueryPort;
        this.objectStoragePort = objectStoragePort;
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
        MediaFile media = mediaPersistencePort.findByIdForUpdate(mediaId)
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        media.ensureOwnedBy(userId);
        if (media.getPurpose() != MediaPurpose.FEED) {
            throw new BusinessException(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        }
        if (mediaUsageQueryPort.isAttachedToFeed(mediaId)) {
            throw new BusinessException(MediaErrorCode.MEDIA_IN_USE);
        }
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
