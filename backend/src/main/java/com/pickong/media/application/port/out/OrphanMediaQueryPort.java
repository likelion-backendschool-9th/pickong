package com.pickong.media.application.port.out;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 어디에도 연결되지 않은 사진을 고르는 포트 (정리 스케줄러, #307 · #171). saved_place_photos(savedplace) · feed_photos(feed) 테이블을 읽음.
 * media는 savedplace · feed에 의존할 수 없어서(blueprint 6.2) 조회 SQL로 읽음 (6.1 조회 예외).
 * 구현: media.adapter.out.persistence.query.MediaUsageQueryAdapter
 */
public interface OrphanMediaQueryPort {

    /**
     * 저장 장소 사진(SAVED_PLACE) 중 어느 저장 장소에도 붙지 않았고 createdBefore보다 먼저 만든 사진 id를 id 오름차순으로.
     * 업로드 상태는 따지지 않습니다(업로드 중 · 확인됨 · 실패 모두).
     *
     * @param afterId 이 id보다 큰 것만 (배치를 이어서 고를 때. 처음은 0)
     */
    List<Long> findOrphanSavedPlaceMediaIds(OffsetDateTime createdBefore, long afterId, int limit);

    /**
     * 게시물 사진(FEED) 중 어느 게시물(feed_photos)에도 붙지 않았고 createdBefore보다 먼저 만든 사진 id를 id 오름차순으로 (#171).
     * 업로드 상태는 따지지 않습니다(업로드 중 · 확인됨 · 실패 모두). 게시물을 지워 연결이 CASCADE로 끊긴 사진도 여기에 들어갑니다.
     *
     * @param afterId 이 id보다 큰 것만 (배치를 이어서 고를 때. 처음은 0)
     */
    List<Long> findOrphanFeedMediaIds(OffsetDateTime createdBefore, long afterId, int limit);
}
