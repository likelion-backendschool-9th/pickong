package com.pickong.media.application.port.out;

/**
 * 사진이 어딘가에 쓰이는지 조회하는 포트. feed_photos(feed) · saved_place_photos(savedplace) 테이블을 읽음
 * media는 feed · savedplace에 의존할 수 없어서(blueprint 6.2) 조회 SQL로 읽음 (6.1 조회 예외)
 * 구현: media.adapter.out.persistence.query.MediaUsageQueryAdapter
 */
public interface MediaUsageQueryPort {

    // 이 사진이 게시물에 붙어 있는지
    boolean isAttachedToFeed(long mediaId);

    // 이 사진이 저장 장소에 붙어 있는지 (#293)
    boolean isAttachedToSavedPlace(long mediaId);
}
