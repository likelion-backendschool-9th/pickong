package com.pickong.place.application.dto;

import com.pickong.common.domain.BoundingBox;

/**
 * 복합 건물 안에서만 찾는 범위 (#264). 주소가 같고 {@code bounds} 안에 있는 장소가 그 건물의 장소입니다.
 * <p>프론트는 주소가 같고 서로 10m 이내로 이어지는 장소를 한 건물로 묶고(frontend {@code complexBuildings.ts}),
 * 그 장소들이 차지하는 영역을 보냅니다. 서버는 이 영역을 같은 기준(10m)만큼 넓혀 찾습니다.
 *
 * @param address 건물 주소. 앞뒤 공백을 뺀 값이고 비어 있지 않음
 * @param bounds  건물 장소들이 차지하는 영역 (넓히기 전)
 */
public record BuildingScope(String address, BoundingBox bounds) {

    public BuildingScope {
        if (address == null || address.isBlank()) {
            throw new IllegalArgumentException("건물 주소가 필요합니다");
        }
        if (bounds == null) {
            throw new IllegalArgumentException("건물 영역이 필요합니다");
        }
        address = address.strip();
    }
}
