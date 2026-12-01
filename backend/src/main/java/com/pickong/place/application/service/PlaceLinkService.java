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
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceLinkService implements PlaceLinkUseCase {

    private final PlacePersistencePort places;

    public PlaceLinkService(PlacePersistencePort places) {
        this.places = places;
    }

    /** 1. 중복을 합침 → 2. 연결할 수 있는 장소만 한 번에 조회 → 3. 하나라도 빠졌으면 404 */
    @Override
    @Transactional(readOnly = true)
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
