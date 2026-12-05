package com.pickong.savedplace.application.dto;

/**
 * 내 장소 만들기 (#312): 지도에서 지정한 위치에 장소를 만들고 내 지도에 저장합니다.
 * 공개 범위는 받지 않습니다(내 장소는 항상 비공개, place의 CustomPlaceService 참고).
 *
 * @param latitude  null이면 위치를 지정하지 않은 것 (400 INVALID_COORDINATES)
 * @param longitude null이면 위치를 지정하지 않은 것
 */
public record CreateMyPlaceCommand(long userId, String name, String category, String description,
                                   Double latitude, Double longitude) {
}
