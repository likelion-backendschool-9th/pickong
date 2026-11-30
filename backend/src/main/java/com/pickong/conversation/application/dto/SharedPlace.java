package com.pickong.conversation.application.dto;

import java.util.UUID;

/**
 * 메시지에 붙은 장소 카드 (#236). 볼 때마다 places의 지금 값을 읽습니다.
 * 지워졌거나 공개가 아닌 장소는 이 값 없이(null) '찾을 수 없는 장소'로 보여 줍니다.
 *
 * @param publicId   장소 공개 id (응답의 place.id)
 * @param sourceType 장소 출처. CUSTOM이면 사용자가 지도에서 직접 등록한 장소
 */
public record SharedPlace(UUID publicId, String name, String address, String region, double lat, double lng,
                          String category, String sourceType, String visibility, String description, String imageUrl) {
}
