package com.pickong.savedplace.application.port.in;

import com.pickong.savedplace.application.dto.SaveSavedPlacesCommand;
import com.pickong.savedplace.application.dto.SaveSavedPlacesResult;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.dto.UpdateSavedPlacesCommand;
import java.util.Collection;
import java.util.List;

/** 저장 장소 저장 · 수정 · 삭제. 본인이 저장한 장소만 다룹니다 (backend_blueprint.md 4장 savedplace). */
public interface SavedPlaceCommandUseCase {

    /**
     * 장소를 저장합니다. 이미 저장한 장소는 새로 만들지 않고 linkedPlaceIds로 돌려줍니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 NO_PLACE_SELECTED · TOO_MANY_PLACES,
     *         404 PLACE_NOT_FOUND(하나라도 없거나 볼 수 없으면 아무것도 저장하지 않음)
     */
    SaveSavedPlacesResult save(SaveSavedPlacesCommand command);

    /**
     * 방문 상태 · 메모를 바꾸고, 바뀐 뒤의 저장 장소(본인 것, 지금 볼 수 있는 장소)를 돌려줍니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 TOO_MANY_PLACES · MEMO_TOO_LONG
     */
    List<SavedPlaceResult> update(UpdateSavedPlacesCommand command);

    /**
     * 일정 방문 기록(plan)에서 다녀온 장소를 '방문 완료'로 바꿉니다.
     * 내 지도에 저장한 장소만 바꾸고, 저장하지 않은 장소는 저장하지 않고 건너뜁니다(저장 여부는 화면이 먼저 묻고 저장함).
     *
     * @param placeIds 장소 내부 id
     */
    void markVisited(long userId, Collection<Long> placeIds);

    /**
     * 저장 기록만 지웁니다. 공용 장소와 일정의 장소는 지우지 않습니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 TOO_MANY_PLACES
     */
    void delete(long userId, List<Long> ids);

    /**
     * 탈퇴 회원 익명화 때 그 회원의 저장 장소를 모두 지웁니다 (#357). 사진 연결은 함께 지워지고,
     * 컬렉션 구성 장소는 {@link #delete}와 같이 지우기 직전 이벤트로 먼저 정리됩니다. 없으면 아무것도 하지 않습니다.
     * 남이 이 회원의 컬렉션에서 가져간 저장 장소(출처 컬렉션)는 그 회원의 것이라 지우지 않습니다.
     */
    void deleteAllOf(long userId);

    /**
     * 회원의 저장 장소 중 ids를 id 순서로 공유 잠금({@code FOR SHARE})하고, 잠근 id를 돌려줍니다.
     * 다른 회원 것 · 이미 지워진 것은 빠집니다. 잠금은 부르는 쪽 트랜잭션이 끝날 때 풀리므로 트랜잭션 안에서만 부를 수 있습니다.
     * <p>컬렉션 담기용(#348): 잠근 동안 저장 장소 삭제가 기다리므로, 담은 뒤 삭제가 FK에 걸리지 않습니다.
     * 삭제와 같은 순서(저장 장소 → 컬렉션)가 되도록 컬렉션을 잠그기 전에 부릅니다.
     */
    List<Long> lockMineForShare(long userId, List<Long> ids);
}
