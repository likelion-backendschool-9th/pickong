package com.pickong.savedplace.application.service;

import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import com.pickong.savedplace.application.port.out.SavedPlacePersistencePort;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import com.pickong.savedplace.domain.model.SavedPlace;
import com.pickong.savedplace.domain.vo.SavedPlaceOrigin;
import com.pickong.savedplace.domain.vo.SavedPlaceSource;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 장소 만들기 (#312). 장소는 place가 만들고(savedplace → place, blueprint 6.2), 내 지도 저장은 여기서 합니다.
 * 한 트랜잭션이라 장소만 생기고 내 지도에 없는 상태가 남지 않습니다.
 */
@Service
public class MyPlaceService implements MyPlaceUseCase {

    private final CustomPlaceUseCase customPlaces;
    private final SavedPlacePersistencePort savedPlaces;
    private final SavedPlaceQueryPort savedPlaceQuery;
    private final Clock clock;

    public MyPlaceService(CustomPlaceUseCase customPlaces, SavedPlacePersistencePort savedPlaces,
                          SavedPlaceQueryPort savedPlaceQuery, Clock clock) {
        this.customPlaces = customPlaces;
        this.savedPlaces = savedPlaces;
        this.savedPlaceQuery = savedPlaceQuery;
        this.clock = clock;
    }

    /** 1. 장소 만들기(place, 입력 검증) → 2. 내 지도에 저장(출처: 직접 등록) → 3. 저장 장소로 다시 읽기 */
    @Override
    @Transactional
    public SavedPlaceResult create(CreateMyPlaceCommand command) {
        CustomPlaceCreated place = customPlaces.create(new CreateCustomPlaceCommand(
                command.userId(), command.name(), command.category(), command.description(),
                command.latitude(), command.longitude()));
        SavedPlaceOrigin origin = new SavedPlaceOrigin(SavedPlaceSource.CUSTOM, null, null, null);
        savedPlaces.saveIfAbsent(SavedPlace.create(command.userId(), place.id(), origin, OffsetDateTime.now(clock)));
        return savedPlaceQuery.findByUserIdAndPlace(command.userId(), place.publicId())
                .orElseThrow(() -> new IllegalStateException("방금 만든 내 장소를 읽지 못했습니다: " + place.publicId()));
    }
}
