package com.pickong.media.application.service;

import com.pickong.media.application.dto.CleanupResult;
import com.pickong.media.application.port.in.FeedPhotoCleanupUseCase;
import com.pickong.media.application.port.out.OrphanMediaQueryPort;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * 어느 게시물에도 붙지 않고 남은 게시물 사진 정리 (#171). 트랜잭션 없이 대상을 id 순으로 나눠 고르고, 사진마다 따로 지웁니다.
 * 처리할 사진이 없으면 아무것도 하지 않아 여러 번 돌아도 됩니다. 구조는 저장 장소 사진 정리(#307)와 같습니다.
 */
@Service
@EnableConfigurationProperties(FeedPhotoCleanupProperties.class)
public class FeedPhotoCleanupService implements FeedPhotoCleanupUseCase {

    private static final Logger log = LoggerFactory.getLogger(FeedPhotoCleanupService.class);

    private final OrphanMediaQueryPort orphans;
    private final OrphanFeedPhotoDeleter deleter;
    private final FeedPhotoCleanupProperties properties;
    private final Clock clock;

    public FeedPhotoCleanupService(OrphanMediaQueryPort orphans, OrphanFeedPhotoDeleter deleter,
                                   FeedPhotoCleanupProperties properties, Clock clock) {
        this.orphans = orphans;
        this.deleter = deleter;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 1. 기준 시각(지금 - 유예 시간)을 한 번 정함 → 2. 마지막으로 본 id 다음부터 배치만큼 고름 → 3. 사진마다 삭제(실패는 기록만) →
     * 4. 최대 개수에 닿거나 더 없으면 끝. 실패한 사진도 id가 지나가므로 같은 실행에서 다시 고르지 않습니다.
     */
    @Override
    public CleanupResult cleanUp() {
        OffsetDateTime createdBefore = OffsetDateTime.now(clock).minus(properties.grace());
        int deleted = 0;
        int skipped = 0;
        int failed = 0;
        int handled = 0;
        long afterId = 0;
        while (handled < properties.maxPerRun()) {
            int limit = Math.min(properties.batchSize(), properties.maxPerRun() - handled);
            List<Long> ids = orphans.findOrphanFeedMediaIds(createdBefore, afterId, limit);
            if (ids.isEmpty()) {
                break;
            }
            for (long mediaId : ids) {
                try {
                    if (deleter.deleteIfOrphan(mediaId)) {
                        deleted++;
                    } else {
                        skipped++;
                    }
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("게시물 사진 정리 실패, 다음 실행에서 다시 시도 mediaId={}", mediaId, e);
                }
            }
            handled += ids.size();
            afterId = ids.getLast();
        }
        return new CleanupResult(deleted, skipped, failed);
    }
}
