package com.pickong.savedplace.application.port.out;

import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.Optional;

/** 저장 장소 화면 조회. */
public interface SavedPlaceQueryPort {

    /** 회원이 저장했고 지금 볼 수 있는 장소. 최근에 저장한 순서입니다. */
    List<SavedPlaceResult> findByUserId(long userId);

    /** findByUserId 중 ids에 해당하는 것만. 같은 순서입니다. */
    List<SavedPlaceResult> findByUserIdAndIds(long userId, Collection<Long> ids);

    /**
     * 회원이 그 장소를 저장한 기록. 남의 내 장소를 가져와 복제본으로 저장했으면 원본 공개 id로도 찾습니다(#509).
     * 원래 게시물에서 장소를 열어도 "저장됨"과 내 기록이 보입니다.
     */
    Optional<SavedPlaceResult> findByUserIdAndPlace(long userId, UUID placeId);

    /**
     * 이 장소가 회원이 볼 수 있는 게시물에 올라가 있는지 (#312). 내 장소(비공개)는 게시물에 올리면 그 게시물의 공개 범위를 따라
     * 다른 회원도 볼 수 있습니다. 게시물 공개 범위 · 차단 · 삭제 · 숨김 기준은 저장 출처 게시물과 같습니다.
     */
    boolean isPlaceOnReadableFeed(long userId, UUID placeId);
}
