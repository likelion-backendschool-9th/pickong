package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.CleanupResult;

/**
 * 연결 없이 남은 저장 장소 사진 정리 (#307). 정리 스케줄러가 부릅니다.
 * <ul>
 *   <li>저장 장소를 지우면 saved_place_photos만 CASCADE로 지워지고 사진 기록 · 파일이 남음</li>
 *   <li>올리고 확인까지 했지만 등록하지 않은 사진 (DELETE /media/{id}는 게시물 사진만 지움)</li>
 *   <li>업로드를 멈췄거나 확인에 실패한 사진 (PENDING · FAILED)</li>
 * </ul>
 * 게시물 · 채팅 사진은 다루지 않습니다(#171).
 */
public interface SavedPlacePhotoCleanupUseCase {

    /**
     * 만든 지 유예 시간(기본 24시간)이 지났고 어느 저장 장소에도 붙지 않은 저장 장소 사진을, 한 번에 최대 개수(기본 1000장)까지
     * 사진마다 따로 지웁니다. 한 장이 실패해도 나머지는 계속하고, 실패한 사진은 다음 실행에서 다시 시도합니다.
     */
    CleanupResult cleanUp();
}
