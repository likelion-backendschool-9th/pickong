package com.pickong.place.application.dto;

/**
 * 회원이 지도에서 위치를 지정해 만드는 내 장소 (#312).
 * 공개 범위는 받지 않습니다. 내 장소는 항상 비공개(PRIVATE)이고, 공개 지도에 올리는 길은 제보뿐입니다.
 *
 * @param ownerId   만든 회원 (places.owner_id)
 * @param latitude  null이면 위치를 지정하지 않은 것 (400 INVALID_COORDINATES)
 * @param longitude null이면 위치를 지정하지 않은 것
 */
public record CreateCustomPlaceCommand(long ownerId, String name, String category, String description,
                                       Double latitude, Double longitude) {
}
