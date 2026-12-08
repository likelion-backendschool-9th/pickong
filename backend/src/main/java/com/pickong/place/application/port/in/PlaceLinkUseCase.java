package com.pickong.place.application.port.in;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * 다른 모듈(feed · plan)이 장소를 연결하기 전에, 장소 공개 id를 내부 id로 바꾸면서 연결해도 되는 장소인지 확인함
 * 연결할 수 있는 장소: 삭제되지 않았고, 공개이거나 연결하는 회원이 만든 장소
 * <p>
 * 확인한 장소 행을 공유 잠금(FOR SHARE)으로 잡아 연결을 저장할 때까지 삭제되지 않게 합니다(#538).
 * 그래서 연결을 저장하는 쓰기 트랜잭션 안에서만 부릅니다.
 */
public interface PlaceLinkUseCase {

    /**
     * 장소 공개 id → 내부 id. 하나라도 연결할 수 없으면 전부 거절함
     *
     * @return 공개 id → 내부 id (빈 목록이면 빈 Map)
     * @throws com.pickong.common.error.BusinessException 404 PLACE_NOT_FOUND
     *         (없는 장소 · 삭제된 장소 · 남의 비공개 장소. 남의 비공개 장소가 있다는 걸 숨기려고 모두 같은 404)
     */
    Map<UUID, Long> resolveLinkable(Long userId, Collection<UUID> placePublicIds);
}
