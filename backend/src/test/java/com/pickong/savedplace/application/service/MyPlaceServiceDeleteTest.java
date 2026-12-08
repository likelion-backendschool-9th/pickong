package com.pickong.savedplace.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.place.application.port.in.CustomPlaceUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.savedplace.application.port.out.SavedPlacePersistencePort;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import com.pickong.savedplace.domain.model.SavedPlace;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** 내 장소 삭제(#508)의 조합 순서. 실제 SQL · HTTP는 MyPlaceDeleteIntegrationTest */
class MyPlaceServiceDeleteTest {

    private static final long ME = 7L;
    private static final UUID PLACE = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final CustomPlaceUseCase customPlaces = mock(CustomPlaceUseCase.class);
    private final SavedPlacePersistencePort savedPlaces = mock(SavedPlacePersistencePort.class);
    private final SavedPlaceCommandUseCase commands = mock(SavedPlaceCommandUseCase.class);
    private final MyPlaceService service = new MyPlaceService(customPlaces, savedPlaces, mock(SavedPlaceQueryPort.class),
            commands, Clock.systemUTC());

    @Test
    @DisplayName("place가 장소를 지운 뒤, 그 장소를 담은 내 저장 장소를 저장 장소 삭제 흐름으로 지운다")
    void deletesPlaceThenMySavedPlace() {
        given(customPlaces.delete(ME, PLACE)).willReturn(5L);
        given(savedPlaces.findMineByPlaceIds(ME, List.of(5L)))
                .willReturn(List.of(SavedPlace.builder().id(30L).userId(ME).placeId(5L).build()));

        service.delete(ME, PLACE);

        InOrder order = inOrder(customPlaces, commands);
        order.verify(customPlaces).delete(ME, PLACE);
        order.verify(commands).delete(ME, List.of(30L));
    }

    @Test
    @DisplayName("내 장소가 아니면 place의 404를 그대로 내고, 저장 장소는 건드리지 않는다")
    void notMinePlace() {
        given(customPlaces.delete(ME, PLACE)).willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT));

        assertThatThrownBy(() -> service.delete(ME, PLACE)).isInstanceOf(BusinessException.class);
        verify(savedPlaces, never()).findMineByPlaceIds(anyLong(), anyList());
        verify(commands, never()).delete(anyLong(), anyList());
    }
}
