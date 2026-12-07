package com.pickong.savedplace.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.pickong.place.application.port.in.PlaceSubmissionUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceInfo;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.SavedPlaceQueryUseCase.ListItem;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SavedPlaceQueryServiceTest {

    @Test
    void checksAllSavedPlacesInOneBatchAndKeepsTheirOrder() {
        var savedPlaces = mock(SavedPlaceQueryPort.class);
        var photos = mock(SavedPlacePhotoUrls.class);
        var submissions = mock(PlaceSubmissionUseCase.class);
        var service = new SavedPlaceQueryService(savedPlaces, photos, submissions);
        UUID eligible = UUID.randomUUID();
        UUID ineligible = UUID.randomUUID();
        var first = savedPlace(2, ineligible);
        var second = savedPlace(1, eligible);
        List<SavedPlaceResult> rows = List.of(first, second);
        List<UUID> placeIds = List.of(ineligible, eligible);
        given(savedPlaces.findByUserId(4L)).willReturn(rows);
        given(photos.sign(rows)).willReturn(rows);
        given(submissions.findEligibleSourceIds(4L, placeIds)).willReturn(Set.of(eligible));
        given(submissions.findLatestSubmissionStatuses(4L, placeIds)).willReturn(Map.of(ineligible, "PENDING"));

        assertThat(service.myList(4L))
                .containsExactly(new ListItem(first, false, "PENDING"), new ListItem(second, true, null));
        verify(submissions).findEligibleSourceIds(4L, placeIds);
        verify(submissions).findLatestSubmissionStatuses(4L, placeIds);
        verifyNoMoreInteractions(submissions);
    }

    private static SavedPlaceResult savedPlace(long id, UUID placeId) {
        var place = new SavedPlaceInfo(placeId, "저장한 장소", null, null, 37.5, 127, "SHOP", "CUSTOM",
                "PRIVATE", null, null, null);
        return new SavedPlaceResult(id, place, "VISITED", null, "CUSTOM", null, null,
                OffsetDateTime.parse("2026-12-02T06:00:00Z"), null);
    }
}
