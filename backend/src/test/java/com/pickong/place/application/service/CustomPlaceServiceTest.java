package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.domain.Visibility;
import com.pickong.place.application.dto.CreateCustomPlaceCommand;
import com.pickong.place.application.dto.CustomPlaceCreated;
import com.pickong.place.application.dto.MyCustomPlace;
import com.pickong.place.application.dto.UpdateCustomPlaceCommand;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.event.CustomPlaceDeletingEvent;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 내 장소 만들기 (#312): 항상 CUSTOM · 비공개 · 만든 사람, 입력 검증. 실제 SQL은 MyPlaceIntegrationTest.
 * 내 장소 수정 (#507): 보낸 값만 바꿈, 등록과 같은 검증. 실제 SQL · HTTP는 MyCustomPlaceControllerIntegrationTest
 * 내 장소 삭제 (#508): 잠금 → 이벤트 → 소프트 삭제 순서와 404. 게시물 · 일정 · 저장 장소까지 실제 SQL은 MyPlaceDeleteIntegrationTest
 */
class CustomPlaceServiceTest {

    private static final long ME = 7L;

    private final PlacePersistencePort places = mock(PlacePersistencePort.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CustomPlaceService service =
            new CustomPlaceService(places, events, Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC));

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

    private static final UUID PLACE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T00:00:00Z");

    private void givenMyPlace() {
        given(places.findOwnCustomPlaceForUpdate(ME, PLACE)).willReturn(Optional.of(Place.builder()
                .id(5L).publicId(PLACE).sourceType(PlaceSourceType.CUSTOM).visibility(Visibility.PRIVATE).ownerId(ME)
                .name("노을 벤치").category("CAFE").description("산책길 끝").location(new GeoPoint(37.5, 127.0))
                .build()));
    }

    private static UpdateCustomPlaceCommand update(String name, String category, String description) {
        return new UpdateCustomPlaceCommand(ME, PLACE, name, category, description);
    }

    @Test
    @DisplayName("수정: 보낸 값만 바꾸고(앞뒤 공백 제거) 나머지는 그대로, 공개 범위는 PRIVATE")
    void updatesOnlyGivenFields() {
        givenMyPlace();
        given(places.categoryExists("PARK")).willReturn(true);

        MyCustomPlace renamed = service.update(update("  강변 벤치  ", null, null));

        verify(places).updateCustomPlace(5L, "강변 벤치", "CAFE", "산책길 끝", NOW);
        assertThat(renamed.name()).isEqualTo("강변 벤치");
        assertThat(renamed.category()).isEqualTo("CAFE");
        assertThat(renamed.description()).isEqualTo("산책길 끝");
        assertThat(renamed.visibility()).isEqualTo("PRIVATE");

        MyCustomPlace recategorized = service.update(update(null, "PARK", null));
        verify(places).updateCustomPlace(5L, "노을 벤치", "PARK", "산책길 끝", NOW);
        assertThat(recategorized.category()).isEqualTo("PARK");
    }

    @Test
    @DisplayName("수정: 설명은 빈 문자열(공백만 포함)이면 지우고, null이면 그대로")
    void clearsDescriptionWhenBlank() {
        givenMyPlace();

        assertThat(service.update(update(null, null, "   ")).description()).isNull();
        verify(places).updateCustomPlace(5L, "노을 벤치", "CAFE", null, NOW);
    }

    @Test
    @DisplayName("수정: 내 CUSTOM 장소가 아니면(포트가 비어 있으면) 404 PLACE_NOT_FOUND, 아무것도 바꾸지 않음")
    void notMinePlaceIsNotFound() {
        given(places.findOwnCustomPlaceForUpdate(ME, PLACE)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(update("벤치", null, null)))
                .extracting("errorCode").isEqualTo(PlaceErrorCode.PLACE_NOT_FOUND);
        verify(places, never()).updateCustomPlace(anyLong(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("수정: 보낸 값은 등록과 같은 오류 코드로 검사하고, 오류면 아무것도 바꾸지 않음")
    void validatesLikeCreate() {
        givenMyPlace();

        assertUpdateError(update(" ", null, null), PlaceErrorCode.SUBMISSION_NAME_REQUIRED);
        assertUpdateError(update("가".repeat(41), null, null), PlaceErrorCode.NAME_TOO_LONG);
        assertUpdateError(update(null, " ", null), PlaceErrorCode.CATEGORY_REQUIRED);
        assertUpdateError(update(null, "NOPE", null), PlaceErrorCode.INVALID_CATEGORY);
        assertUpdateError(update(null, null, "가".repeat(201)), PlaceErrorCode.DESCRIPTION_TOO_LONG);
        verify(places, never()).updateCustomPlace(anyLong(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("수정: 이름은 등록과 같이 40자까지 된다")
    void nameUpTo40() {
        givenMyPlace();

        assertThat(service.update(update("가".repeat(40), null, null)).name()).hasSize(40);
    }

    @Test
    @DisplayName("수정: 빈 본문이나 지금과 같은 값이면 저장하지 않아 updated_at이 그대로이고, 응답은 지금 값")
    void skipsUpdateWhenNothingChanges() {
        givenMyPlace();

        assertThat(service.update(update(null, null, null)).name()).isEqualTo("노을 벤치");
        assertThat(service.update(update(" 노을 벤치 ", "CAFE", "산책길 끝")).description()).isEqualTo("산책길 끝");
        verify(places, never()).updateCustomPlace(anyLong(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("삭제: 내 장소를 잠가 읽은 뒤 게시물 · 일정 정리 이벤트를 발행하고 소프트 삭제, 내부 id를 돌려줌")
    void deletesAfterLockAndEvent() {
        givenMyPlace();

        assertThat(service.delete(ME, PLACE)).isEqualTo(5L);

        InOrder order = inOrder(places, events);
        order.verify(places).findOwnCustomPlaceForUpdate(ME, PLACE);
        order.verify(events).publishEvent(new CustomPlaceDeletingEvent(ME, 5L));
        order.verify(places).softDeleteCustomPlace(5L, NOW);
    }

    @Test
    @DisplayName("삭제: 내 CUSTOM 장소가 아니면(남의 장소 · SYSTEM · 이미 지움 · 없음) 404, 이벤트도 삭제도 없음")
    void deleteNotMineIsNotFound() {
        given(places.findOwnCustomPlaceForUpdate(ME, PLACE)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(ME, PLACE))
                .extracting("errorCode").isEqualTo(PlaceErrorCode.PLACE_NOT_FOUND);
        verify(events, never()).publishEvent(any(Object.class));
        verify(places, never()).softDeleteCustomPlace(anyLong(), any());
    }

    private void assertUpdateError(UpdateCustomPlaceCommand command, PlaceErrorCode expected) {
        assertThatThrownBy(() -> service.update(command)).extracting("errorCode").isEqualTo(expected);
    }

    private void assertError(CreateCustomPlaceCommand command, PlaceErrorCode expected) {
        assertThatThrownBy(() -> service.create(command)).extracting("errorCode").isEqualTo(expected);
        verify(places, never()).save(any());
    }
}
