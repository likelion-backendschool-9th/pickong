package com.pickong.media.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.dto.PrivateMediaLink;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.application.port.out.ObjectStoragePort.DownloadUrl;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaDownloadService implements MediaDownloadUseCase {

    private final MediaPersistencePort mediaPersistencePort;
    private final ObjectStoragePort objectStoragePort;

    public MediaDownloadService(MediaPersistencePort mediaPersistencePort, ObjectStoragePort objectStoragePort) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.objectStoragePort = objectStoragePort;
    }

    /** 1. 사진 읽기 → 2. 비공개 용도이고 확인이 끝난 사진만 → 3. 그 용도의 버킷 · 유효 시간으로 서명만 계산 (R2를 부르지 않음) */
    @Override
    @Transactional(readOnly = true)
    public PrivateMediaLink privateDownloadUrl(Long mediaId) {
        MediaFile media = mediaPersistencePort.findById(mediaId)
                .filter(m -> m.access() == MediaAccess.PRIVATE && m.isConfirmed())
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        DownloadUrl download = objectStoragePort.createDownloadUrl(media.getPurpose(), media.getStorageKey());
        return new PrivateMediaLink(download.url(), download.validFor());
    }
}
