package com.pickong.place.application.dto;

import java.util.UUID;

/**
 * 내가 직접 등록한 장소 한 곳 ({@code CustomPlaceUseCase.listMine}, #506).
 * 남이 공유한 장소를 가져와 만든 복제본(#509)도 내 소유라 포함됩니다.
 *
 * @param visibility 내 장소는 항상 PRIVATE입니다(#312)
 * @param imageUrl   장소 기본 사진 주소. 내 장소에는 보통 없어 null이고, 개인 사진은 저장 장소 사진(#301)입니다
 */
public record MyCustomPlace(
        UUID publicId,
        String name,
        String address,
        String region,
        double latitude,
        double longitude,
        String category,
        String visibility,
        String description,
        String imageUrl) {
}
