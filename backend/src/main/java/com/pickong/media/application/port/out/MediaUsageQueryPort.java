package com.pickong.media.application.port.out;

/**
 * 사진이 어딘가에 쓰이는지 조회하는 포트. feed_photos(feed) · saved_place_photos(savedplace) · collections(collection) · report_media · reports(moderation) 테이블을 읽음
 * media는 feed · savedplace · collection · moderation에 의존할 수 없어서(blueprint 6.2) 조회 SQL로 읽음 (6.1 조회 예외)
 * 구현: media.adapter.out.persistence.query.MediaUsageQueryAdapter
 */
public interface MediaUsageQueryPort {

    // 이 사진이 게시물에 붙어 있는지
    boolean isAttachedToFeed(long mediaId);

    // 이 사진이 저장 장소에 붙어 있는지 (#293)
    boolean isAttachedToSavedPlace(long mediaId);

    // 이 사진이 컬렉션 표지(collections.cover_media_id)인지 (#171 정리에서 제외. 표지 지정 API가 생겨도 표지가 깨지지 않게)
    boolean isCollectionCover(long mediaId);

    // 이 사진이 처리 대기(PENDING) 신고의 증거(report_media)인지 (#362). 정리 스케줄러 · 사진 삭제 API가 지우지 않음
    boolean isPendingReportEvidence(long mediaId);
}
