package com.pickong.savedplace.application.port.out;

import java.time.OffsetDateTime;
import java.util.Optional;

/** 저장 장소 사진 연결 저장소 (saved_place_photos, V48). 사진 파일은 media 모듈이 관리합니다. */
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

    /** @return 이 저장 장소의 사진이면 그 사진 파일 id(media_id). 없거나 다른 저장 장소의 사진이면 빈 값 */
    Optional<Long> findMediaId(long savedPlaceId, long photoId);

    /**
     * 연결 행을 바로 지웁니다 (#293). 같은 트랜잭션에서 media가 SQL로 '사용 중'인지 확인하므로
     * JPA 쓰기 지연 없이 즉시 DB에 반영해야 합니다.
     */
    void delete(long photoId);

    /**
     * 연결 행이 가리키는 사진을 바꿉니다 (사진 바꾸기). 순서(position)와 연결 id는 그대로이고 created_at만 바꿉니다.
     * 지우고 다시 넣지 않아 UNIQUE(saved_place_id, position)에 걸리지 않습니다.
     * {@link #delete}처럼 같은 트랜잭션에서 media가 SQL로 '사용 중'인지 확인하므로 즉시 DB에 반영합니다.
     */
    void replaceMedia(long photoId, long mediaId, OffsetDateTime createdAt);
}
