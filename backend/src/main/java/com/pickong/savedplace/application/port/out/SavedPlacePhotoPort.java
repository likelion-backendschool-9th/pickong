package com.pickong.savedplace.application.port.out;

import java.time.OffsetDateTime;

/** 저장 장소 사진 연결 저장소 (saved_place_photos, V43). 사진 파일은 media 모듈이 관리합니다. */
public interface SavedPlacePhotoPort {

    /**
     * 이 회원의 저장 장소 행을 잠급니다. 같은 장소에 사진을 동시에 붙여도 장수 확인과 순서(position)가 겹치지 않게
     * 호출한 트랜잭션이 끝날 때까지 잠금을 유지합니다.
     *
     * @return 없거나 남의 저장 장소면 false
     */
    boolean lockMine(long userId, long savedPlaceId);

    /** 이 저장 장소에 붙은 사진 수 */
    int countPhotos(long savedPlaceId);

    /** 이 사진이 이미 어느 저장 장소에 붙어 있는지 */
    boolean isAttached(long mediaId);

    /** @return 새 연결 행의 id */
    long insert(long savedPlaceId, long mediaId, int position, OffsetDateTime createdAt);
}
