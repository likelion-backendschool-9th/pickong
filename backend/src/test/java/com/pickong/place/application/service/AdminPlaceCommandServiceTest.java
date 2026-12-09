package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.port.in.AdminPlaceMediaAccessUseCase;
import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import com.pickong.place.application.dto.CreateAdminPlaceCommand;
import com.pickong.place.application.dto.CreateAdminPlaceCommand.ExceptionHours;
import com.pickong.place.application.dto.CreateAdminPlaceCommand.WeeklyHours;
import com.pickong.place.application.dto.UpdateAdminPlaceCommand;
import com.pickong.place.application.port.out.AdminPlaceMutationPort;
import com.pickong.place.application.port.out.AdminPlaceMutationPort.EditableFields;
import com.pickong.place.application.port.out.AdminPlaceMutationPort.LockedPlace;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import com.pickong.place.application.port.out.PlaceHoursPersistencePort;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

class AdminPlaceCommandServiceTest {

    private static final long ADMIN_ID = 19L;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 25);
    private final PlacePersistencePort places = mock(PlacePersistencePort.class);
    private final AdminPlaceMutationPort mutations = mock(AdminPlaceMutationPort.class);
    private final PlaceHoursPersistencePort hours = mock(PlaceHoursPersistencePort.class);
    private final AdminPlaceQueryPort queries = mock(AdminPlaceQueryPort.class);
    private final AdminActionLogUseCase audit = mock(AdminActionLogUseCase.class);
    private final AdminPlaceWriteAccessUseCase access = mock(AdminPlaceWriteAccessUseCase.class);
    private final Clock clock = Clock.systemUTC();
    private final AdminPlaceMediaAccessUseCase media = mock(AdminPlaceMediaAccessUseCase.class);
    private final AdminPlaceCommandService service =
            new AdminPlaceCommandService(places, mutations, hours, queries, audit, access, media, clock);

    @BeforeEach
    void allowAdmin() {
        when(access.canCreatePlace(ADMIN_ID)).thenReturn(true);
    }

    @Test
    void createsAPublicSystemPlaceWithServerIdentityAndOneAuditRecord() {
        var place = ArgumentCaptor.forClass(Place.class);
        stubPersistence();

        var detail = service.create(ADMIN_ID, new CreateAdminPlaceCommand("\u00A0Cafe ", "\u3000Address\u0085",
                "CAFE", 0d, 0d, List.of(), List.of(), null));

        verify(places).save(place.capture());
        Place saved = place.getValue();
        assertThat(saved.getPublicId()).isNotNull().isEqualTo(detail.summary().id());
        assertThat(saved.getSourceType()).isEqualTo(PlaceSourceType.SYSTEM);
        assertThat(saved.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(saved.getName()).isEqualTo("Cafe");
        assertThat(saved.getAddress()).isEqualTo("Address");
        assertThat(saved.getDeletedAt()).isNull();
        assertThat(saved.getOwnerId()).isNull();
        assertThat(saved.getImageUrl()).isNull();
        assertThat(saved.getImageMediaId()).isNull();
        verify(hours).insertBusinessHours(42L, List.of());
        verify(hours).insertHoursExceptions(42L, List.of());
        OffsetDateTime createdAt = saved.getCreatedAt();
        verify(audit).record(new AdminActionLogEntry(ADMIN_ID, "CREATE_PLACE", "PLACE", 42L, null, null, null, createdAt));
        verify(queries).findActivePublicPlace(saved.getPublicId());
    }

    @Test
    void writesBothSchedulesWithTheGeneratedPlaceId() {
        stubPersistence();

        service.create(ADMIN_ID, command(
                List.of(new WeeklyHours(1, 0, 1440, false), new WeeklyHours(2, 1439, 2879, false)),
                List.of(new ExceptionHours(DATE, true, null, null, "\u3000"))));

        verify(hours).insertBusinessHours(eq(42L), argThat(rows ->
                rows.size() == 2 && rows.getFirst().getCloseTime() == 1440 && rows.getLast().getCloseTime() == 2879));
        verify(hours).insertHoursExceptions(eq(42L), argThat(rows -> rows.size() == 1 && rows.getFirst().isClosed()
                && rows.getFirst().getOpenTime() == null && rows.getFirst().getCloseTime() == null
                && rows.getFirst().getNote() == null));
    }

    @ParameterizedTest
    @MethodSource("invalidCommands")
    void rejectsInvalidCommandsBeforeWriting(CreateAdminPlaceCommand input) {
        assertThatThrownBy(() -> service.create(ADMIN_ID, input)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        verifyNoInteractions(places, hours, audit, queries);
    }

    @Test
    void deniedAdminCannotWrite() {
        assertThatThrownBy(() -> service.create(999L, command(List.of(), List.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(places, hours, audit, queries);
    }

    @ParameterizedTest
    @MethodSource("patches")
    void appliesOnlySuppliedScalars(UpdateAdminPlaceCommand input, EditableFields expected) {
        UUID id = stubUpdate("SYSTEM");
        service.update(ADMIN_ID, id, input);

        verify(mutations).update(eq(42L), eq(expected), eq(!expected.location().equals(new GeoPoint(37, 127))), any());
        verifyNoInteractions(media, hours, places);
        verify(audit).record(argThat(entry -> entry.actionType().equals("UPDATE_PLACE") && entry.targetId() == 42));
    }

    private static Stream<Arguments> patches() {
        return Stream.of(
                Arguments.of(update(" New ", null, null, null, null), fields("New", null, "CAFE", 37, 127)),
                Arguments.of(update(null, " Address ", null, null, null), fields("Cafe", "Address", "CAFE", 37, 127)),
                Arguments.of(update(null, null, "SHOP", null, null), fields("Cafe", null, "SHOP", 37, 127)),
                Arguments.of(update(null, null, null, 0d, null), fields("Cafe", null, "CAFE", 0, 127)),
                Arguments.of(update(null, null, null, null, 0d), fields("Cafe", null, "CAFE", 37, 0)),
                Arguments.of(update(null, null, null, 12d, 14d), fields("Cafe", null, "CAFE", 12, 14)),
                Arguments.of(update("New", "Address", "SHOP", 12d, 14d), fields("New", "Address", "SHOP", 12, 14)));
    }

    @Test
    void identicalPatchDoesNotWriteOrAudit() {
        UUID id = stubUpdate("SYSTEM");
        var current = queries.findActivePublicPlace(id).orElseThrow();
        assertThat(service.update(ADMIN_ID, id, update(" Cafe ", null, null, 37d, null))).isSameAs(current);
        verify(mutations).lockActivePublic(id);
        verifyNoMoreInteractions(mutations);
        verifyNoInteractions(hours, audit, media, places);
    }

    @ParameterizedTest
    @MethodSource("invalidUpdates")
    void invalidUpdatesHaveNoWrites(UpdateAdminPlaceCommand input) {
        UUID id = stubUpdate("SYSTEM");
        assertThatThrownBy(() -> service.update(ADMIN_ID, id, input)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        verifyNoInteractions(hours, audit, media, places);
        verify(mutations, never()).update(anyLong(), any(), anyBoolean(), any());
    }

    private static Stream<UpdateAdminPlaceCommand> invalidUpdates() {
        return Stream.of(update(null, null, null, null, null), update(" ", null, null, null, null),
                update(null, null, "UNKNOWN", null, null), update(null, null, null, Double.NaN, null),
                update(null, null, null, null, 181d));
    }

    @Test
    void deniesUpdatesAndDeletionBeforeLocking() {
        assertThatThrownBy(() -> service.update(999L, UUID.randomUUID(), update("new", null, null, null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service.delete(999L, UUID.randomUUID())).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(mutations, hours, audit, media, places);
    }

    @Test
    void absentOrInactivePlaceHasSameErrorAndLegacySourceCannotBeModified() {
        assertThatThrownBy(() -> service.update(ADMIN_ID, UUID.randomUUID(), update("new", null, null, null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(PlaceErrorCode.PLACE_NOT_FOUND));
        UUID legacy = stubUpdate("LEGACY");
        assertThatThrownBy(() -> service.update(ADMIN_ID, legacy, update("new", null, null, null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(PlaceErrorCode.PLACE_NOT_MANAGEABLE));
        verifyNoInteractions(hours, audit, media, places);
    }

    private UUID stubUpdate(String source) {
        UUID id = UUID.randomUUID();
        when(mutations.lockActivePublic(id)).thenReturn(Optional.of(
                new LockedPlace(42, source, fields("Cafe", null, "CAFE", 37, 127))));
        when(queries.findActivePublicPlace(id)).thenReturn(Optional.of(new AdminPlaceDetail(
                new AdminPlaceSummary(id, "Cafe", null, "CAFE", source, null), "PUBLIC", 37, 127, List.of(), List.of(), null, null)));
        return id;
    }

    private static UpdateAdminPlaceCommand update(String name, String address, String category, Double lat, Double lng) {
        return new UpdateAdminPlaceCommand(name, address, category, lat, lng, null, null, false, null);
    }

    private static EditableFields fields(String name, String address, String category, double lat, double lng) {
        return new EditableFields(name, address, category, new GeoPoint(lat, lng), 2L, "https://example.invalid/old");
    }

    private static Stream<CreateAdminPlaceCommand> invalidCommands() {
        var hours = new WeeklyHours(0, 0, 1440, false);
        var exception = new ExceptionHours(DATE, true, null, null, null);
        return Stream.of(
                new CreateAdminPlaceCommand("", "Address", "CAFE", 0d, 0d, List.of(), List.of(), null),
                new CreateAdminPlaceCommand("Cafe", "\u00a0\u3000", "CAFE", 0d, 0d, List.of(), List.of(), null),
                new CreateAdminPlaceCommand("Cafe", "Address", "OLD_IMPORT", 0d, 0d, List.of(), List.of(), null),
                new CreateAdminPlaceCommand("Cafe", "Address", "CAFE", Double.NaN, 0d, List.of(), List.of(), null),
                new CreateAdminPlaceCommand("Cafe", "Address", "CAFE", 0d, Double.POSITIVE_INFINITY, List.of(), List.of(), null),
                new CreateAdminPlaceCommand("Cafe", "Address", "CAFE", 0d, 181d, List.of(), List.of(), null),
                command(List.of(hours, hours), List.of()), command(List.of(), List.of(exception, exception)),
                command(List.of(new WeeklyHours(7, 0, 0, true)), List.of()),
                command(List.of(new WeeklyHours(-1, 0, 0, true)), List.of()),
                command(List.of(new WeeklyHours(1, 0, 1, true)), List.of()),
                command(List.of(new WeeklyHours(1, -1, 60, false)), List.of()),
                command(List.of(new WeeklyHours(1, 1440, 1500, false)), List.of()),
                command(List.of(new WeeklyHours(1, 60, 60, false)), List.of()),
                command(List.of(new WeeklyHours(1, 60, 59, false)), List.of()),
                command(List.of(new WeeklyHours(1, 1439, 2880, false)), List.of()),
                command(List.of(), List.of(new ExceptionHours(DATE, true, 0, 0, null))),
                command(List.of(), List.of(new ExceptionHours(DATE, false, null, 60, null))),
                command(null, List.of()), command(List.of(), null));
    }

    private void stubPersistence() {
        when(places.save(any())).thenAnswer(call -> call.<Place>getArgument(0).toBuilder().id(42L).build());
        when(queries.findActivePublicPlace(any())).thenAnswer(call -> Optional.of(new AdminPlaceDetail(
                new AdminPlaceSummary(call.<UUID>getArgument(0), "Cafe", "Address", "CAFE", "SYSTEM", null),
                "PUBLIC", 0, 0, List.of(), List.of(), null, null)));
    }

    private static CreateAdminPlaceCommand command(List<WeeklyHours> weekly, List<ExceptionHours> exceptions) {
        return new CreateAdminPlaceCommand("Cafe", "Address", "CAFE", 37.5665, 126.978, weekly, exceptions, null);
    }
}
