package com.pickong.place.adapter.in.web.request;

/** 회원이 검토한 제보 입력. 주소와 좌표는 서버가 원본 장소에서 읽습니다. */
public record SubmitPlaceRequest(String sourcePlaceId, String name, String category, String description) {
}
