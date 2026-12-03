package com.pickong.placeimport.application.port.out;

import java.util.Collection;
import java.util.Set;

/** 후보 장소의 지금 상태: 회원이 이미 저장했는지, 아직 공개 · 삭제 전인지 (saved_places · places 읽기 전용 조회, backend_blueprint 6.1). */
public interface SavedPlaceLookupPort {

    /** placeIds(장소 공개 id) 중 회원이 저장한 것 */
    Set<String> savedAmong(long userId, Collection<String> placeIds);

    /**
     * placeIds 중 아직 후보로 보여 줄 수 있는 장소(공개 · 삭제 전, 매칭과 같은 기준). 저장된 후보는 결과 재사용 · 30일 보관 동안
     * 그대로 남으므로, 그 사이에 지워졌거나 공개가 끝난 장소를 읽을 때 거릅니다.
     */
    Set<String> availableAmong(Collection<String> placeIds);
}
