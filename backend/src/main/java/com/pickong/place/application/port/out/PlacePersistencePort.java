package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.Place;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 공개 장소 저장. 제보 승인이 같은 트랜잭션에서 호출합니다. */
public interface PlacePersistencePort {

    /** 새 장소를 저장하고 DB id가 채워진 값을 돌려줍니다. */
    Place save(Place place);

    /** 내부 id에 해당하는 공개 id. 없는 id는 맵에 없습니다. */
    Map<Long, UUID> findPublicIdsByIds(Collection<Long> placeIds);

    /** 공개 id 중 userId가 연결할 수 있는 장소(삭제 안 됨 + 공개이거나 본인 것)만 공개 id → 내부 id로 */
    Map<UUID, Long> findLinkableIds(Long userId, Collection<UUID> publicIds);

    /** place_categories에 있는 카테고리 코드인지 (places.category FK와 같은 기준, #312) */
    boolean categoryExists(String code);

    /** 접수 트랜잭션 동안 본인 소유의 활성 CUSTOM/PRIVATE 원본을 잠급니다. */
    Optional<SubmissionSource> findSubmissionSourceForShare(long ownerId, UUID publicId);

    record SubmissionSource(String address, Double latitude, Double longitude) {
    }

    /** 공개 장소 전체. 비공개 · 삭제된 장소는 제외합니다. 대기 · 반려 제보는 이 테이블에 없습니다. */
    List<Place> findAll();
}
