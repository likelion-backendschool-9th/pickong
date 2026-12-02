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
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaDownloadService implements MediaDownloadUseCase {

    /**
     * 게시물 사진 서명 시각을 맞추는 단위 (#231). 게시물 사진 유효 시간(1시간)보다 짧아야 받는 순간 남은 시간이 보장됨
     * <pre>
     * 10:00 ──────── 10:30 ──────── 11:00
     *  10:00~10:29에 만든 주소는 모두 "10:00 서명, 11:00 만료" (남은 시간 30~60분)
     * </pre>
     */
    static final Duration FEED_SIGNING_WINDOW = Duration.ofMinutes(30);

    private final MediaPersistencePort mediaPersistencePort;
    private final ObjectStoragePort objectStoragePort;
    private final Clock clock;

    public MediaDownloadService(MediaPersistencePort mediaPersistencePort, ObjectStoragePort objectStoragePort, Clock clock) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.objectStoragePort = objectStoragePort;
        this.clock = clock;
    }

    /** 1. 사진 읽기 → 2. 비공개 용도이고 확인이 끝난 사진만 → 3. 그 용도의 버킷 · 유효 시간으로 서명만 계산 (저장소를 부르지 않음) */
    @Override
    @Transactional(readOnly = true)
    public PrivateMediaLink privateDownloadUrl(Long mediaId) {
        MediaFile media = mediaPersistencePort.findById(mediaId)
                .filter(m -> m.access() == MediaAccess.PRIVATE && m.isConfirmed())
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        DownloadUrl download = objectStoragePort.createDownloadUrl(media.getPurpose(), media.getStorageKey());
        return new PrivateMediaLink(download.url(), download.validFor());
    }

    /** 1. 지금 시각을 30분 단위로 내림 → 2. key마다 그 시각으로 서명. 한 응답의 사진은 모두 같은 서명 시각 */
    @Override
    public Map<String, String> feedPhotoUrls(Collection<String> storageKeys) {
        return windowSignedUrls(MediaPurpose.FEED, storageKeys);
    }

    /** 게시물 사진과 같은 버킷 · 같은 서명 방식 (#292) */
    @Override
    public Map<String, String> savedPlacePhotoUrls(Collection<String> storageKeys) {
        return windowSignedUrls(MediaPurpose.SAVED_PLACE, storageKeys);
    }

    private Map<String, String> windowSignedUrls(MediaPurpose purpose, Collection<String> storageKeys) {
        if (storageKeys.isEmpty()) {
            return Map.of();
        }
        Instant signedAt = windowStart(clock.instant(), FEED_SIGNING_WINDOW);
        Map<String, String> urls = new LinkedHashMap<>();
        for (String key : storageKeys) {
            urls.computeIfAbsent(key, k -> objectStoragePort.createDownloadUrl(purpose, k, signedAt).url());
        }
        return urls;
    }

    // now가 속한 구간의 시작. 1970-01-01T00:00Z부터 window 단위로 자름 (30분이면 정각 · 30분)
    static Instant windowStart(Instant now, Duration window) {
        long seconds = window.getSeconds();
        return Instant.ofEpochSecond(Math.floorDiv(now.getEpochSecond(), seconds) * seconds);
    }
}
