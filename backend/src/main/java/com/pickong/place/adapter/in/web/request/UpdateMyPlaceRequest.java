package com.pickong.place.adapter.in.web.request;

/**
 * {@code PATCH /places/{placeId}} 본문 (#507). 보낸 필드만 바뀝니다.
 * 공개 범위(visibility) 등 다른 필드는 받지 않아, 보내도 무시됩니다(내 장소는 항상 비공개, #312).
 *
 * @param description 빈 문자열이면 설명을 지웁니다
 */
public record UpdateMyPlaceRequest(String name, String category, String description) {
}
