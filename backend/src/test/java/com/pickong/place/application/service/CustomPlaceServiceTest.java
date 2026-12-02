package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.common.domain.Visibility;
import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 내 장소 만들기 (#312): 항상 CUSTOM · 비공개 · 만든 사람, 입력 검증. 실제 SQL은 MyPlaceIntegrationTest */
class CustomPlaceServiceTest {

    private static final long ME = 7L;

    private final PlacePersistencePort places = mock(PlacePersistencePort.class);
    private final CustomPlaceService service =
            new CustomPlaceService(places, Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        given(places.categoryExists("CAFE")).willReturn(true);
        given(places.save(any())).willAnswer(call -> ((Place) call.getArgument(0)).toBuilder().id(100L).build());
    }

    private static CreateCustomPlaceCommand command(String name, String category, String description, Double lat, Double lng) {
        return new CreateCustomPlaceCommand(ME, name, category, description, lat, lng);
    }

    @Test
    @DisplayName("CUSTOM · 비공개(PRIVATE) · 만든 사람으로 저장하고, 이름 · 설명은 앞뒤 공백을 지움")
    void createsPrivateCustomPlace() {
        CustomPlaceCreated created = service.create(command("  노을 벤치  ", "CAFE", "  산책길  ", 37.5, 127.0));

        ArgumentCaptor<Place> saved = ArgumentCaptor.forClass(Place.class);
        verify(places).save(saved.capture());
        Place place = saved.getValue();
        assertThat(place.getSourceType()).isEqualTo(PlaceSourceType.CUSTOM);
        assertThat(place.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(place.getOwnerId()).isEqualTo(ME);
        assertThat(place.getName()).isEqualTo("노을 벤치");
        assertThat(place.getDescription()).isEqualTo("산책길");
        assertThat(place.getLocation().latitude()).isEqualTo(37.5);
        assertThat(place.getImageUrl()).isNull();
        assertThat(created.id()).isEqualTo(100L);
        assertThat(created.publicId()).isEqualTo(place.getPublicId()).isNotNull();
    }

    @Test
    @DisplayName("빈 설명은 null로 저장")
    void blankDescription() {
        service.create(command("벤치", "CAFE", "   ", 37.5, 127.0));

        ArgumentCaptor<Place> saved = ArgumentCaptor.forClass(Place.class);
        verify(places).save(saved.capture());
        assertThat(saved.getValue().getDescription()).isNull();
    }

    @Test
    @DisplayName("이름: 없으면 SUBMISSION_NAME_REQUIRED, 40자 초과면 NAME_TOO_LONG (40자는 통과)")
    void name() {
        assertError(command(" ", "CAFE", null, 37.5, 127.0), PlaceErrorCode.SUBMISSION_NAME_REQUIRED);
        assertError(command(null, "CAFE", null, 37.5, 127.0), PlaceErrorCode.SUBMISSION_NAME_REQUIRED);
        assertError(command("가".repeat(41), "CAFE", null, 37.5, 127.0), PlaceErrorCode.NAME_TOO_LONG);
        service.create(command("가".repeat(40), "CAFE", null, 37.5, 127.0));
    }

    @Test
    @DisplayName("카테고리: 없으면 CATEGORY_REQUIRED, place_categories에 없으면 INVALID_CATEGORY")
    void category() {
        assertError(command("벤치", null, null, 37.5, 127.0), PlaceErrorCode.CATEGORY_REQUIRED);
        assertError(command("벤치", "NOPE", null, 37.5, 127.0), PlaceErrorCode.INVALID_CATEGORY);
    }

    @Test
    @DisplayName("설명 200자 초과면 DESCRIPTION_TOO_LONG")
    void description() {
        assertError(command("벤치", "CAFE", "가".repeat(201), 37.5, 127.0), PlaceErrorCode.DESCRIPTION_TOO_LONG);
    }

    @Test
    @DisplayName("좌표: 없거나 범위 밖 · 무한대면 INVALID_COORDINATES")
    void coordinates() {
        assertError(command("벤치", "CAFE", null, null, 127.0), PlaceErrorCode.INVALID_COORDINATES);
        assertError(command("벤치", "CAFE", null, 37.5, null), PlaceErrorCode.INVALID_COORDINATES);
        assertError(command("벤치", "CAFE", null, 91.0, 127.0), PlaceErrorCode.INVALID_COORDINATES);
        assertError(command("벤치", "CAFE", null, 37.5, 181.0), PlaceErrorCode.INVALID_COORDINATES);
        assertError(command("벤치", "CAFE", null, Double.NaN, 127.0), PlaceErrorCode.INVALID_COORDINATES);
    }

    private void assertError(CreateCustomPlaceCommand command, PlaceErrorCode expected) {
        assertThatThrownBy(() -> service.create(command)).extracting("errorCode").isEqualTo(expected);
        verify(places, never()).save(any());
    }
}
