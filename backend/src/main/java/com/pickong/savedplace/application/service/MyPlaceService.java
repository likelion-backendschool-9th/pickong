package com.pickong.savedplace.application.service;

import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.savedplace.application.dto.CreateMyPlaceCommand;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.MyPlaceUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.savedplace.application.port.out.SavedPlacePersistencePort;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import com.pickong.savedplace.domain.model.SavedPlace;
import com.pickong.savedplace.domain.vo.SavedPlaceOrigin;
import com.pickong.savedplace.domain.vo.SavedPlaceSource;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 장소 만들기 (#312) · 삭제 (#508). 장소는 place가 만들고 지우며(savedplace → place, blueprint 6.2),
 * 내 지도 저장 · 삭제는 여기서 합니다. 한 트랜잭션이라 장소와 내 지도가 어긋난 상태가 남지 않습니다.
 */
@Service
public class MyPlaceService implements MyPlaceUseCase {

    private final CustomPlaceUseCase customPlaces;
    private final SavedPlacePersistencePort savedPlaces;
    private final SavedPlaceQueryPort savedPlaceQuery;
    private final SavedPlaceCommandUseCase savedPlaceCommands;
    private final Clock clock;

    public MyPlaceService(CustomPlaceUseCase customPlaces, SavedPlacePersistencePort savedPlaces,
                          SavedPlaceQueryPort savedPlaceQuery, SavedPlaceCommandUseCase savedPlaceCommands, Clock clock) {
        this.customPlaces = customPlaces;
        this.savedPlaces = savedPlaces;
        this.savedPlaceQuery = savedPlaceQuery;
        this.savedPlaceCommands = savedPlaceCommands;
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

    /**
     * 1. 장소 잠금 · 게시물과 일정에서 빼기 · 소프트 삭제(place, 내 장소가 아니면 404) →
     * 2. 내 지도의 저장 장소 삭제(잠금 → SavedPlaceDeletingEvent로 컬렉션 구성 장소 정리 → 삭제, 사진 연결은 FK CASCADE)
     */
    @Override
    @Transactional
    public void delete(long userId, UUID placePublicId) {
        long placeId = customPlaces.delete(userId, placePublicId);
        List<Long> saved = savedPlaces.findMineByPlaceIds(userId, List.of(placeId)).stream()
                .map(SavedPlace::getId)
                .toList();
        savedPlaceCommands.delete(userId, saved);
    }
}
