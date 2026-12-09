package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.Place;
import java.time.OffsetDateTime;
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

    /**
     * 공개 id 중 userId가 연결할 수 있는 장소(삭제 안 됨 + 공개이거나 본인 것)만 공개 id → 내부 id로.
     * 찾은 장소 행은 공유 잠금(FOR SHARE)으로 읽어, 트랜잭션이 끝날 때까지 삭제 · 수정이 기다리게 합니다(#538).
     */
    Map<UUID, Long> findLinkableIds(Long userId, Collection<UUID> publicIds);

    /** place_categories에 있는 카테고리 코드인지 (places.category FK와 같은 기준, #312) */
    boolean categoryExists(String code);

    /** 접수 트랜잭션 동안 본인 소유의 활성 CUSTOM/PRIVATE 원본을 잠급니다. */
    Optional<SubmissionSource> findSubmissionSourceForShare(long ownerId, UUID publicId);

    record SubmissionSource(String address, Double latitude, Double longitude) {
    }

    /**
     * ownerId 소유의, 원본(sourcePlaceId)에서 복제한 살아 있는 CUSTOM 장소의 내부 id (#509).
     * 없으면 원본을 복사해 비공개로 만들고, 동시에 다른 요청이 먼저 만들었으면 그 장소를 돌려줍니다.
     * 원본이 없거나 삭제됐거나 CUSTOM이 아니면 비어 있습니다.
     */
    Optional<Long> copyCustomPlace(long ownerId, long sourcePlaceId, OffsetDateTime now);

    /** ownerId 소유의 삭제되지 않은 CUSTOM 장소, 최신순(created_at DESC, id DESC) (#506) */
    List<Place> findCustomPlacesByOwner(long ownerId);

    /**
     * ownerId 소유의 삭제되지 않은 CUSTOM 장소를 행 잠금(FOR UPDATE)으로 읽습니다 (#507).
     * 남의 장소 · SYSTEM · 삭제된 장소 · 없는 id는 비어 있습니다. 동시 수정 · 삭제는 이 잠금으로 차례로 처리됩니다.
     */
    Optional<Place> findOwnCustomPlaceForUpdate(long ownerId, UUID publicId);

    /** 장소의 이름 · 카테고리 · 설명과 updated_at을 바꿉니다. 공개 범위 · 위치 · 소유자는 바꾸지 않습니다 (#507) */
    void updateCustomPlace(long placeId, String name, String category, String description, OffsetDateTime now);

    /** 장소를 소프트 삭제(deleted_at · updated_at)합니다. 행은 남아 다른 모듈의 FK가 그대로입니다 (#508) */
    void softDeleteCustomPlace(long placeId, OffsetDateTime now);

    /** 공개 장소 전체. 비공개 · 삭제된 장소는 제외합니다. 대기 · 반려 제보는 이 테이블에 없습니다. */
    List<Place> findAll();
}
