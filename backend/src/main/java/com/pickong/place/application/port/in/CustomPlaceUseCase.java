package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.dto.MyCustomPlace;
import com.pickong.place.application.dto.UpdateCustomPlaceCommand;
import java.util.List;
import java.util.UUID;

/**
 * 내 장소 만들기 (#312): 회원이 지도에서 지정한 위치에 CUSTOM 장소를 만듭니다. 내가 만든 장소 목록(#506) · 수정(#507) · 삭제(#508)도 합니다.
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

    /**
     * 남의 내 장소(CUSTOM)를 가져올 때 쓸 내 복제본의 내부 id (#509). 이미 같은 원본에서 복제한 살아 있는 장소가 있으면
     * 그것을, 없으면 이름 · 주소 · 지역 · 위치 · 카테고리 · 설명을 복사해 CUSTOM · 비공개 · ownerId 소유로 새로 만듭니다.
     * 원본을 볼 수 있는지는 부르는 쪽이 먼저 확인합니다. 부르는 쪽 트랜잭션 안에서 불러야 저장과 함께 되돌아갑니다.
     *
     * @param sourcePlaceId 원본 장소의 내부 id. 삭제되지 않은 CUSTOM 장소여야 합니다.
     * @throws IllegalArgumentException 원본이 없거나, 삭제됐거나, CUSTOM이 아닐 때
     */
    long copyFor(long ownerId, long sourcePlaceId);

    /**
     * 내가 직접 등록한 장소 목록 (#506): 내 소유 · CUSTOM · 삭제되지 않은 장소를 최신순(만든 시각, 같으면 나중 id 먼저)으로.
     * 남의 장소 · SYSTEM 장소 · 삭제된 장소는 빠집니다. 가져와 만든 복제본(#509)도 내 소유라 나옵니다.
     */
    List<MyCustomPlace> listMine(long ownerId);

    /**
     * 내가 직접 등록한 장소 수정 (#507). 보낸 값만 등록과 같은 규칙으로 검사해 바꾸고, 공개 범위는 그대로(PRIVATE) 둡니다.
     * 설명은 빈 문자열이면 지웁니다. 장소 행을 잠그고 바꿔 동시 수정 · 삭제와 겹치지 않습니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND (남의 장소 · SYSTEM · 삭제됨 · 없음),
     *         400 SUBMISSION_NAME_REQUIRED · NAME_TOO_LONG · CATEGORY_REQUIRED · INVALID_CATEGORY · DESCRIPTION_TOO_LONG
     */
    MyCustomPlace update(UpdateCustomPlaceCommand command);

    /**
     * 내가 직접 등록한 장소 삭제 (#508). 장소 행을 잠그고, {@code CustomPlaceDeletingEvent}로 게시물 · 일정에서 이 장소를 빼게 한 뒤
     * 소프트 삭제(deleted_at)합니다. 내 지도의 저장 장소는 부르는 쪽(savedplace)이 같은 트랜잭션에서 지웁니다.
     * 남이 가져간 복제본(#509)은 그 회원의 장소라 그대로 남습니다.
     *
     * @return 지운 장소의 내부 id
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND (남의 장소 · SYSTEM · 삭제됨 · 없음)
     */
    long delete(long ownerId, UUID publicId);
}
