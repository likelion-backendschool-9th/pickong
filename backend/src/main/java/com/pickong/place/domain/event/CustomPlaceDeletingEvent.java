package com.pickong.place.domain.event;

/**
 * 직접 등록한 장소(CUSTOM)를 소프트 삭제하기 직전에 같은 트랜잭션에서 발행합니다 (#508, backend_blueprint.md 6.3).
 * feed는 게시물에서 이 장소 연결을 빼고, plan은 일정에서 이 장소를 뺍니다. 게시물 · 일정은 장소를 고르지 않은 상태처럼 남습니다.
 * 동기 리스너라 하나라도 실패하면 장소 삭제도 함께 되돌아갑니다.
 *
 * @param ownerId 장소 주인
 * @param placeId 지울 장소의 내부 id
 */
public record CustomPlaceDeletingEvent(long ownerId, long placeId) {
}
