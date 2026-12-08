package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdminPlaceQueryServiceTest {

    private final AdminPlaceQueryPort port = mock(AdminPlaceQueryPort.class);
    private final AdminPlaceQueryService service = new AdminPlaceQueryService(port);
    private final UUID id = UUID.randomUUID();
    private final AdminPlaceSummary place = new AdminPlaceSummary(id, "Legacy place", null, "CAFE", "OLD_IMPORT", null);

    @Test
    void listPreservesTheSourceString() {
        when(port.findActivePublicPlaces()).thenReturn(List.of(place));

        assertThat(service.list()).containsExactly(place);
    }

    @Test
    void listCanBeEmpty() {
        when(port.findActivePublicPlaces()).thenReturn(List.of());

        assertThat(service.list()).isEmpty();
    }

    @Test
    void detailReturnsTheOrderedSchedulesFromThePort() {
        var detail = new AdminPlaceDetail(place, "PUBLIC", 37.5665, 126.978,
                List.of(new AdminPlaceDetail.BusinessHours(1, 0, 1440, false)), List.of(), null, null);
        when(port.findActivePublicPlace(id)).thenReturn(Optional.of(detail));

        assertThat(service.get(id)).isEqualTo(detail);
    }

    @Test
    void detailCanHaveNoSchedules() {
        var detail = new AdminPlaceDetail(place, "PUBLIC", 37.5665, 126.978, List.of(), List.of(), null, null);
        when(port.findActivePublicPlace(id)).thenReturn(Optional.of(detail));

        assertThat(service.get(id).businessHours()).isEmpty();
        assertThat(service.get(id).hoursExceptions()).isEmpty();
    }

    @Test
    void missingDetailUsesThePlaceError() {
        when(port.findActivePublicPlace(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id)).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(PlaceErrorCode.PLACE_NOT_FOUND));
    }
}
