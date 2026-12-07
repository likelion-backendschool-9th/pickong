package com.pickong.savedplace.application.port.out;

import com.pickong.savedplace.domain.model.SavedPlace;
import java.util.Collection;
import java.util.List;

/** 저장 장소 쓰기 저장소. saved_places만 다룹니다. */
public interface SavedPlacePersistencePort {

    /**
     * 아직 저장하지 않은 장소면 저장하고 true, 이미 저장되어 있으면 아무것도 하지 않고 false를 돌려줍니다.
     * 같은 회원 · 같은 장소를 동시에 저장해도 UNIQUE(user_id, place_id) 위반 없이 한 건만 남습니다.
     */
    boolean saveIfAbsent(SavedPlace savedPlace);

    /** 회원의 저장 장소 중 ids에 해당하는 것. 다른 회원 것은 빠집니다. */
    List<SavedPlace> findMine(long userId, Collection<Long> ids);

    /** 회원의 저장 장소 중 장소 내부 id가 placeIds인 것. 저장하지 않은 장소는 빠집니다. */
    List<SavedPlace> findMineByPlaceIds(long userId, Collection<Long> placeIds);

    /**
     * 삭제용: 회원의 저장 장소 중 ids를 id 순서로 잠그고({@code FOR UPDATE}) 그 id를 돌려줍니다. 다른 회원 것은 빠집니다.
     * 잠근 동안 컬렉션 담기({@code FOR SHARE})가 이 장소를 새로 담지 못해, 컬렉션 정리 뒤 FK 위반이 생기지 않습니다(#348).
     */
    List<Long> lockMine(long userId, Collection<Long> ids);

    /** 탈퇴 정리용: 회원의 저장 장소를 모두 {@link #lockMine}과 같은 id 순서로 잠그고 그 id를 돌려줍니다. */
    List<Long> lockAllMine(long userId);

    /** 컬렉션 담기용: 회원의 저장 장소 중 ids를 id 순서로 공유 잠금({@code FOR SHARE})하고 그 id를 돌려줍니다. 다른 회원 것은 빠집니다. */
    List<Long> lockMineForShare(long userId, Collection<Long> ids);

    /** 방문 상태 · 메모 등 바뀐 값을 저장합니다. */
    void updateAll(List<SavedPlace> savedPlaces);

    /** 회원의 저장 장소 중 ids를 지웁니다. 다른 회원 것은 지우지 않습니다. */
    void deleteMine(long userId, Collection<Long> ids);
}
