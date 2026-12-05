package com.pickong.savedplace.adapter.in.web.request;

/**
 * POST /places 요청 본문 (#312): {@code {"name":"…","lat":37.5,"lng":127.0,"category":"CAFE","description":"…"}}
 * <p>
 * 예전 화면이 보내던 visibility · imageUrl은 받지 않습니다(알 수 없는 항목은 무시). 내 장소는 항상 비공개이고,
 * 사진은 만든 뒤 저장 장소 사진(POST /saved-places/{id}/photos, #301)으로 올립니다.
 */
public record CreateMyPlaceRequest(String name, Double lat, Double lng, String category, String description) {
}
