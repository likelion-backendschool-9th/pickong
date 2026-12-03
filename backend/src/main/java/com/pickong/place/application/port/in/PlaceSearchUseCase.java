package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.PlaceSearchItem;
import java.util.List;

/**
 * 이름으로 공개 장소 찾기. 지금은 링크 가져오기(placeimport)가 추출한 장소 이름을 우리 DB의 장소와 맞출 때 씁니다
 * (backend_blueprint 5.3.1). 외부 지도 API는 부르지 않습니다.
 */
public interface PlaceSearchUseCase {

    /**
     * 공백 · 대소문자를 무시하고 이름이 서로 포함되는 공개 장소. 이름이 같은 장소가 먼저, 그다음 이름 길이가 가까운 순입니다.
     * 공백을 뺀 이름이 2자보다 짧으면 빈 목록입니다.
     *
     * @param limit 최대 개수 (1~50)
     */
    List<PlaceSearchItem> searchByName(String name, int limit);
}
