package com.pickong.place.application.dto;

import java.util.UUID;

/**
 * 만든 내 장소의 id. savedplace가 같은 트랜잭션에서 내 지도에 저장할 때 내부 id를 씁니다.
 *
 * @param id       places.id (내부 id, 응답에는 내보내지 않음)
 * @param publicId places.public_id
 */
public record CustomPlaceCreated(long id, UUID publicId) {
}
