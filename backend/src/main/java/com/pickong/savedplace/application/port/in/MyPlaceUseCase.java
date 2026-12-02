package com.pickong.savedplace.application.port.in;

import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.dto.SavedPlaceResult;

/**
 * 내 장소 만들기 (#312). 장소 직접 추가 · 게시물 작성의 장소 연결 · 링크 가져오기의 위치 바로잡기가 함께 씁니다.
 * 장소 제보(place의 PlaceSubmissionUseCase)와는 별개입니다. 공개 지도에 올리는 길은 제보뿐입니다.
 */
public interface MyPlaceUseCase {

    /**
     * place가 CUSTOM · 비공개 장소를 만들고, 같은 트랜잭션에서 내 지도에 저장(source_type CUSTOM)합니다.
     * 둘 중 하나라도 실패하면 함께 되돌아갑니다.
     *
     * @return 만든 장소가 담긴 내 저장 장소 (저장 장소 id 포함)
     * @throws com.pickong.common.error.BusinessException 장소 입력 오류(400)는 place의 CustomPlaceUseCase와 같음
     */
    SavedPlaceResult create(CreateMyPlaceCommand command);
}
