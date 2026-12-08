package com.pickong.savedplace.application.port.in;

import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.UUID;

/**
 * 내 장소 만들기 (#312) · 삭제 (#508). 장소 직접 추가 · 게시물 작성의 장소 연결 · 링크 가져오기의 위치 바로잡기가 함께 씁니다.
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

    /**
     * 내가 직접 등록한 장소 삭제 (#508). place가 장소를 잠그고 게시물 · 일정에서 뺀 뒤 소프트 삭제하고,
     * 같은 트랜잭션에서 내 지도의 저장 장소를 지웁니다(컬렉션 구성 장소 · 저장 장소 사진도 함께 정리).
     * 남이 가져간 복제본(#509)은 그 회원의 장소라 그대로 남습니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND (남의 장소 · SYSTEM · 삭제됨 · 없음)
     */
    void delete(long userId, UUID placePublicId);
}
