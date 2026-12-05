package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;

/**
 * 내 장소 만들기 (#312): 회원이 지도에서 지정한 위치에 CUSTOM 장소를 만듭니다.
 * 내 지도에 저장하는 일은 savedplace가 같은 트랜잭션에서 합니다(place는 savedplace에 의존하지 않음).
 */
public interface CustomPlaceUseCase {

    /**
     * CUSTOM · 만든 사람(owner_id) · 비공개(PRIVATE)로 장소를 만듭니다. 공개 지도에는 나오지 않습니다.
     * 부르는 쪽 트랜잭션 안에서 불러야 장소 생성과 내 지도 저장이 함께 되돌아갑니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 SUBMISSION_NAME_REQUIRED · NAME_TOO_LONG (이름),
     *         400 CATEGORY_REQUIRED · INVALID_CATEGORY (카테고리), 400 DESCRIPTION_TOO_LONG (설명 200자),
     *         400 INVALID_COORDINATES (좌표가 없거나 범위 밖)
     */
    CustomPlaceCreated create(CreateCustomPlaceCommand command);
}
