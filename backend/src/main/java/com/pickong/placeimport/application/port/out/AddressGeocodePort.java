package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.application.dto.GeocodeResult;

/**
 * 주소 → 위도 · 경도(WGS84). 지금은 행정안전부 도로명주소 API(검색 + 좌표제공)이고,
 * 다른 제공자로 바꿀 때 구현만 바꿉니다. 결과 좌표를 우리 DB에 저장할 수 있는 제공자만 씁니다(#333).
 */
public interface AddressGeocodePort {

    /**
     * 한 건물로 정해질 때만 좌표를 돌려줍니다. 결과가 여러 개이거나 없거나 호출에 실패하면 좌표 없이 사유만 돌려주고 예외를 던지지 않습니다.
     *
     * @param address 본문에서 뽑은 주소 (층 · 호수가 섞여 있어도 됨)
     */
    GeocodeResult geocode(String address);
}
