package com.pickong.placeimport.application.port.out;

import java.util.Collection;
import java.util.Set;

/** 회원이 이미 저장한 장소인지 (saved_places 읽기 전용 조회, backend_blueprint 6.1). */
public interface SavedPlaceLookupPort {

    /** placeIds(장소 공개 id) 중 회원이 저장한 것 */
    Set<String> savedAmong(long userId, Collection<String> placeIds);
}
