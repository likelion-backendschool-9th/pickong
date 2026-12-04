package com.pickong.place.application.dto;

import com.pickong.common.domain.BoundingBox;

/**
 * 복합 건물 안에서만 찾는 범위 (#264). 주소가 같고 {@code bounds} 안(경계 포함)에 있는 장소만 찾습니다.
 * <p>건물은 <b>사용자가 지도에서 본 건물</b>입니다. 프론트는 지도에 불러온 장소 중 주소가 같고 서로 10m 이내로 이어지는 장소를
 * 한 건물로 묶고(frontend {@code complexBuildings.ts}), 그 장소들의 좌표를 꼭 맞게 감싼 영역을 보냅니다.
 * 서버는 영역을 넓히지 않습니다. 넓히면 시트에 없는 장소가 결과에 섞이고, 최대 개수 안에서 시트의 장소를 밀어냅니다.
 *
 * @param address 건물 주소. 앞뒤 공백을 뺀 값이고 비어 있지 않음
 * @param bounds  건물 장소들의 좌표를 꼭 맞게 감싼 영역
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
