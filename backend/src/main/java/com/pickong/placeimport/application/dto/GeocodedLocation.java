package com.pickong.placeimport.application.dto;

/**
 * 우리 DB에서 장소를 찾지 못한 후보의 주소를 좌표로 바꾼 위치. 건물 기준이라 실제 매장 입구와 조금 다를 수 있습니다.
 * 화면은 이 위치를 보여 주고, 사용자가 확인하면 내 장소로 등록합니다(자동 저장하지 않음).
 *
 * @param roadAddress 찾은 건물의 도로명주소
 */
public record GeocodedLocation(double latitude, double longitude, String roadAddress) {
}
