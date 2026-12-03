package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.CleanupResult;

/**
 * 어느 게시물에도 붙지 않고 남은 게시물 사진 정리 (#171). 정리 스케줄러가 부릅니다.
 * <ul>
 *   <li>올리고 확인까지 했지만 게시하지 않은 사진 (작성을 그만둔 경우 등)</li>
 *   <li>게시물 수정에서 뺀 사진, 게시물을 지워 feed_photos가 CASCADE로 지워진 사진</li>
 *   <li>업로드를 멈췄거나 확인에 실패한 사진 (PENDING, FAILED)</li>
 * </ul>
 * 저장 장소 사진은 {@link SavedPlacePhotoCleanupUseCase}(#307), 채팅 사진과 관리자 장소 사진은 다루지 않습니다.
 */
public interface FeedPhotoCleanupUseCase {

    /**
     * 만든 지 유예 시간(기본 24시간)이 지났고 어느 게시물에도 붙지 않은 게시물 사진을, 한 번에 최대 개수(기본 1000장)까지
     * 사진마다 따로 지웁니다. 한 장이 실패해도 나머지는 계속하고, 실패한 사진은 다음 실행에서 다시 시도합니다.
     */
    CleanupResult cleanUp();
}
