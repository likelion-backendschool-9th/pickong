package com.pickong.place.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceLinkService implements PlaceLinkUseCase {

    private final PlacePersistencePort places;

    public PlaceLinkService(PlacePersistencePort places) {
        this.places = places;
    }

    /**
     * 1. 중복을 합침 → 2. 연결할 수 있는 장소만 잠가 한 번에 조회 → 3. 하나라도 빠졌으면 404.
     * <p>
     * 2의 공유 잠금은 부르는 쪽(게시물 작성 · 수정, 일정 저장 · 방문 기록)이 연결 행을 저장하고 커밋할 때까지 유지돼야 합니다.
     * 그래야 장소 삭제(#508)와 겹쳐도 지운 장소가 연결되지 않습니다(#538). 그래서 부르는 쪽 쓰기 트랜잭션 안에서만 부릅니다.
     * <ul>
     *   <li>삭제가 먼저 잠갔으면 여기서 기다렸다가, 삭제된 행이 조건에서 빠져 404 PLACE_NOT_FOUND</li>
     *   <li>여기가 먼저 잠갔으면 삭제가 기다렸다가, 커밋된 연결을 삭제 정리 이벤트가 지움</li>
     * </ul>
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, Long> resolveLinkable(Long userId, Collection<UUID> placePublicIds) {
        Set<UUID> wanted = Set.copyOf(placePublicIds);
        if (wanted.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> found = places.findLinkableIds(userId, wanted);
        if (!found.keySet().containsAll(wanted)) {
            throw new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND);
        }
        return found;
    }
}
