package com.pickong.place.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.dto.MyCustomPlace;
import com.pickong.place.application.dto.UpdateCustomPlaceCommand;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.event.CustomPlaceDeletingEvent;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 장소 만들기 (#312) · 직접 등록한 장소 목록 (#506) · 수정 (#507) · 삭제 (#508).
 * <p><b>공개 범위:</b> 내 장소는 항상 PRIVATE입니다. 회원의 지도는 게시물 장소 · SYSTEM 장소 · 내 저장 장소로만 이루어지고,
 * 공개 지도에 올리는 길은 제보(승인되면 SYSTEM 장소로 편입)뿐이라 내 장소의 공개 · 비공개 구분은 쓰이지 않습니다.
 * places.visibility 컬럼과 PUBLIC 값은 영향 범위가 커서 아직 남겨 둡니다(backend_blueprint 8.1).
 */
@Service
public class CustomPlaceService implements CustomPlaceUseCase {

    /** 장소 이름 최대 길이 (화면 입력 제한과 같음) */
    public static final int NAME_MAX = 40;
    /** 설명 최대 길이 (제보와 같음, PlaceSubmission.TEXT_MAX) */
    public static final int DESCRIPTION_MAX = 200;

    private final PlacePersistencePort places;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CustomPlaceService(PlacePersistencePort places, ApplicationEventPublisher events, Clock clock) {
        this.places = places;
        this.events = events;
        this.clock = clock;
    }

    /** 1. 이름 → 2. 카테고리(place_categories) → 3. 설명 → 4. 좌표 → 5. CUSTOM · PRIVATE · owner로 저장 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CustomPlaceCreated create(CreateCustomPlaceCommand command) {
        String name = name(command.name());
        String category = category(command.category());
        String description = description(command.description());
        GeoPoint location = location(command.latitude(), command.longitude());
        OffsetDateTime now = OffsetDateTime.now(clock);
        Place saved = places.save(Place.builder()
                .publicId(UUID.randomUUID())
                .sourceType(PlaceSourceType.CUSTOM)
                .visibility(Visibility.PRIVATE)
                .ownerId(command.ownerId())
                .name(name)
                .category(category)
                .description(description)
                .location(location)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return new CustomPlaceCreated(saved.getId(), saved.getPublicId());
    }

    /** 원본에서 이미 복제한 내 장소가 있으면 그대로, 없으면 새로 복제 (동시 요청은 DB 유니크 인덱스가 하나로 맞춤) */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long copyFor(long ownerId, long sourcePlaceId) {
        return places.copyCustomPlace(ownerId, sourcePlaceId, OffsetDateTime.now(clock))
                .orElseThrow(() -> new IllegalArgumentException("복제할 수 없는 장소입니다: " + sourcePlaceId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MyCustomPlace> listMine(long ownerId) {
        return places.findCustomPlacesByOwner(ownerId).stream().map(CustomPlaceService::toMyCustomPlace).toList();
    }

    /** 1. 내 장소를 잠가 읽기(없으면 404) → 2. 보낸 값만 등록과 같은 규칙으로 검사 → 3. 바뀐 값이 있으면 이름 · 카테고리 · 설명 저장 */
    @Override
    @Transactional
    public MyCustomPlace update(UpdateCustomPlaceCommand command) {
        Place place = places.findOwnCustomPlaceForUpdate(command.ownerId(), command.publicId())
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
        String name = command.name() == null ? place.getName() : name(command.name());
        String category = command.category() == null ? place.getCategory() : category(command.category());
        // 설명은 null이면 그대로, 빈 문자열이면 지움(description()이 null로 바꿈)
        String description = command.description() == null ? place.getDescription() : description(command.description());
        // 바뀐 값이 없으면(빈 본문 · 같은 값) 저장하지 않아 updated_at도 그대로 둡니다
        boolean changed = !Objects.equals(name, place.getName()) || !Objects.equals(category, place.getCategory())
                || !Objects.equals(description, place.getDescription());
        if (changed) {
            places.updateCustomPlace(place.getId(), name, category, description, OffsetDateTime.now(clock));
        }
        return toMyCustomPlace(place.toBuilder().name(name).category(category).description(description).build());
    }

    /**
     * 1. 내 장소를 잠가 읽기(없으면 404) → 2. 게시물 · 일정에서 빼도록 알림(동기 이벤트) → 3. 소프트 삭제.
     * 저장 장소 삭제와 한 트랜잭션이어야 해서 부르는 쪽(savedplace) 트랜잭션 안에서만 부릅니다.
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long delete(long ownerId, UUID publicId) {
        Place place = places.findOwnCustomPlaceForUpdate(ownerId, publicId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
        events.publishEvent(new CustomPlaceDeletingEvent(ownerId, place.getId()));
        places.softDeleteCustomPlace(place.getId(), OffsetDateTime.now(clock));
        return place.getId();
    }

    private static MyCustomPlace toMyCustomPlace(Place place) {
        return new MyCustomPlace(
                place.getPublicId(),
                place.getName(),
                place.getAddress(),
                place.getRegion(),
                place.getLocation().latitude(),
                place.getLocation().longitude(),
                place.getCategory(),
                place.getVisibility().name(),
                place.getDescription(),
                place.getImageUrl());
    }

    private static String name(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(PlaceErrorCode.SUBMISSION_NAME_REQUIRED);
        }
        String name = value.strip();
        if (name.codePointCount(0, name.length()) > NAME_MAX) {
            throw new BusinessException(PlaceErrorCode.NAME_TOO_LONG);
        }
        return name;
    }

    /** places.category는 place_categories FK라, 모르는 값은 DB 오류(500) 전에 400으로 막습니다 */
    private String category(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(PlaceErrorCode.CATEGORY_REQUIRED);
        }
        String category = value.strip();
        if (!places.categoryExists(category)) {
            throw new BusinessException(PlaceErrorCode.INVALID_CATEGORY);
        }
        return category;
    }

    private static String description(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String description = value.strip();
        if (description.codePointCount(0, description.length()) > DESCRIPTION_MAX) {
            throw new BusinessException(PlaceErrorCode.DESCRIPTION_TOO_LONG);
        }
        return description;
    }

    private static GeoPoint location(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || !Double.isFinite(latitude) || !Double.isFinite(longitude)) {
            throw new BusinessException(PlaceErrorCode.INVALID_COORDINATES);
        }
        try {
            return new GeoPoint(latitude, longitude);
        } catch (IllegalArgumentException outOfRange) {
            throw new BusinessException(PlaceErrorCode.INVALID_COORDINATES);
        }
    }
}
