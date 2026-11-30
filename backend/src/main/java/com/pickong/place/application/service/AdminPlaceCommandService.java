package com.pickong.place.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.port.in.AdminPlaceMediaAccessUseCase;
import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.CreateAdminPlaceCommand;
import com.pickong.place.application.dto.UpdateAdminPlaceCommand;
import com.pickong.place.application.port.in.AdminPlaceCommandUseCase;
import com.pickong.place.application.port.out.AdminPlaceMutationPort;
import com.pickong.place.application.port.out.AdminPlaceMutationPort.EditableFields;
import com.pickong.place.application.port.out.AdminPlaceMutationPort.LockedPlace;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import com.pickong.place.application.port.out.PlaceHoursPersistencePort;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.model.BusinessHours;
import com.pickong.place.domain.model.HoursException;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
// Media occupancy and place status must see commits made by the previous lock holder.
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AdminPlaceCommandService implements AdminPlaceCommandUseCase {

    private static final int MINUTES_PER_DAY = 1440;
    private static final Set<String> CATEGORIES = Set.of("CAFE", "RESTAURANT", "PHOTO_SPOT", "SHOP", "EXHIBITION",
            "STREET", "PARK", "ATTRACTION", "STATION", "ETC");
    private static final Pattern EDGE_WHITESPACE = Pattern.compile(
            "^[\\p{javaWhitespace}\\p{javaSpaceChar}\\x{85}]+|[\\p{javaWhitespace}\\p{javaSpaceChar}\\x{85}]+$");

    private final PlacePersistencePort places;
    private final AdminPlaceMutationPort mutations;
    private final PlaceHoursPersistencePort hours;
    private final AdminPlaceQueryPort queries;
    private final AdminActionLogUseCase audit;
    private final AdminPlaceWriteAccessUseCase access;
    private final AdminPlaceMediaAccessUseCase media;
    private final Clock clock;

    public AdminPlaceCommandService(PlacePersistencePort places, AdminPlaceMutationPort mutations, PlaceHoursPersistencePort hours,
            AdminPlaceQueryPort queries, AdminActionLogUseCase audit, AdminPlaceWriteAccessUseCase access,
            AdminPlaceMediaAccessUseCase media, Clock clock) {
        this.places = places;
        this.mutations = mutations;
        this.hours = hours;
        this.queries = queries;
        this.audit = audit;
        this.access = access;
        this.media = media;
        this.clock = clock;
    }

    @Override
    public AdminPlaceDetail create(long adminId, CreateAdminPlaceCommand command) {
        requireWriteAccess(adminId);
        String name = requiredText(command.name());
        String address = requiredText(command.address());
        String category = category(command.category());
        GeoPoint location = location(command.lat(), command.lng());
        List<BusinessHours> weekly = weeklyHours(command.businessHours());
        List<HoursException> exceptions = exceptionHours(command.hoursExceptions());
        Long mediaId = command.mediaId();
        String imageUrl = mediaId == null ? null : newImageUrl(adminId, mediaId);
        UUID publicId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(clock);
        Place place = places.save(Place.builder()
                .publicId(publicId).name(name).address(address).category(category).location(location)
                .sourceType(PlaceSourceType.SYSTEM).visibility(Visibility.PUBLIC)
                .imageMediaId(mediaId).imageUrl(imageUrl)
                .createdAt(now).updatedAt(now).build());
        hours.insertBusinessHours(place.getId(), weekly);
        hours.insertHoursExceptions(place.getId(), exceptions);
        record(adminId, "CREATE_PLACE", place.getId(), null, now);
        return detail(publicId);
    }

    @Override
    public AdminPlaceDetail update(long adminId, UUID placeId, UpdateAdminPlaceCommand command) {
        requireWriteAccess(adminId);
        if (command.isEmpty() || (command.mediaId() != null && (!command.mediaSpecified() || command.mediaId() <= 0))) {
            throw invalidInput();
        }
        LockedPlace target = lockManageable(placeId);
        EditableFields before = target.fields();
        String name = command.name() == null ? before.name() : requiredText(command.name());
        String address = command.address() == null ? before.address() : requiredText(command.address());
        String category = command.category() == null ? before.category() : category(command.category());
        GeoPoint location = location(command.lat() == null ? before.location().latitude() : command.lat(),
                command.lng() == null ? before.location().longitude() : command.lng());
        List<BusinessHours> weekly = command.businessHours() == null ? null : weeklyHours(command.businessHours());
        List<HoursException> exceptions = command.hoursExceptions() == null ? null : exceptionHours(command.hoursExceptions());
        Long mediaId = command.mediaSpecified() ? command.mediaId() : before.imageMediaId();
        String imageUrl = before.imageUrl();
        if (command.mediaSpecified()) {
            if (mediaId == null) {
                imageUrl = null;
            } else if (mediaId.equals(before.imageMediaId())) {
                media.lockConfirmedImage(adminId, mediaId);
                if (queries.isImageInUseByAnotherPlace(mediaId, target.id())) {
                    throw new BusinessException(PlaceErrorCode.PLACE_IMAGE_ALREADY_LINKED);
                }
            } else {
                // PATCH locks only its own place and then the requested media. POST locks media
                // before inserting a new place. The shared reference check does not lock other places.
                imageUrl = newImageUrl(adminId, mediaId);
            }
        }

        AdminPlaceDetail current = detail(placeId);
        boolean moved = before.location().latitude() != location.latitude() || before.location().longitude() != location.longitude();
        boolean photoChanged = !Objects.equals(before.imageMediaId(), mediaId) || !Objects.equals(before.imageUrl(), imageUrl);
        boolean weeklyChanged = weekly != null && !sameBusinessHours(weekly, current.businessHours());
        boolean exceptionsChanged = exceptions != null && !sameHoursExceptions(exceptions, current.hoursExceptions());
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(name, before.name())) changes.add("name");
        if (!Objects.equals(address, before.address())) changes.add("address");
        if (!Objects.equals(category, before.category())) changes.add("category");
        if (moved) changes.add("location");
        if (photoChanged) {
            String action = before.imageMediaId() == null && before.imageUrl() == null ? "photo:linked" : "photo:replaced";
            changes.add(mediaId == null ? "photo:removed" : action);
        }
        if (weeklyChanged) changes.add("businessHours");
        if (exceptionsChanged) changes.add("hoursExceptions");
        if (changes.isEmpty()) {
            return current;
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        mutations.update(target.id(), new EditableFields(name, address, category, location, mediaId, imageUrl), moved, now);
        if (weeklyChanged) {
            hours.replaceBusinessHours(target.id(), weekly);
        }
        if (exceptionsChanged) {
            hours.replaceHoursExceptions(target.id(), exceptions);
        }
        record(adminId, "UPDATE_PLACE", target.id(), String.join(",", changes), now);
        return detail(placeId);
    }

    @Override
    public void delete(long adminId, UUID placeId) {
        requireWriteAccess(adminId);
        LockedPlace target = lockManageable(placeId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        mutations.softDelete(target.id(), now);
        record(adminId, "DELETE_PLACE", target.id(), null, now);
    }

    private LockedPlace lockManageable(UUID placeId) {
        LockedPlace place = mutations.lockActivePublic(placeId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
        if (!PlaceSourceType.SYSTEM.name().equals(place.sourceType())) {
            throw new BusinessException(PlaceErrorCode.PLACE_NOT_MANAGEABLE);
        }
        return place;
    }

    private void requireWriteAccess(long adminId) {
        if (!access.canCreatePlace(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private String newImageUrl(long adminId, long mediaId) {
        String url = media.lockConfirmedImage(adminId, mediaId).url();
        if (queries.isImageInUse(mediaId)) {
            throw new BusinessException(PlaceErrorCode.PLACE_IMAGE_ALREADY_LINKED);
        }
        return url;
    }

    private AdminPlaceDetail detail(UUID placeId) {
        return queries.findActivePublicPlace(placeId)
                .orElseThrow(() -> new IllegalStateException("Active place is not visible in its write transaction"));
    }

    private void record(long adminId, String action, long placeId, String detail, OffsetDateTime now) {
        audit.record(new AdminActionLogEntry(adminId, action, "PLACE", placeId, null, detail, null, now));
    }

    private static boolean sameBusinessHours(List<BusinessHours> rows, List<AdminPlaceDetail.BusinessHours> current) {
        return rows.stream().sorted(Comparator.comparingInt(BusinessHours::getDayOfWeek))
                .map(row -> new AdminPlaceDetail.BusinessHours(row.getDayOfWeek(), row.getOpenTime(), row.getCloseTime(), row.isClosed()))
                .toList().equals(current);
    }

    private static boolean sameHoursExceptions(List<HoursException> rows, List<AdminPlaceDetail.HoursException> current) {
        return rows.stream().sorted(Comparator.comparing(HoursException::getExceptionDate))
                .map(row -> new AdminPlaceDetail.HoursException(row.getExceptionDate(), row.isClosed(), row.getOpenTime(),
                        row.getCloseTime(), row.getNote()))
                .toList().equals(current);
    }

    private static String category(String value) {
        String normalized = requiredText(value);
        if (!CATEGORIES.contains(normalized)) {
            throw invalidInput();
        }
        return normalized;
    }

    private static String requiredText(String value) {
        String normalized = normalizedText(value);
        if (normalized == null) {
            throw invalidInput();
        }
        return normalized;
    }

    private static GeoPoint location(Double lat, Double lng) {
        if (lat == null || lng == null || !Double.isFinite(lat) || !Double.isFinite(lng)) {
            throw invalidInput();
        }
        try {
            return new GeoPoint(lat, lng);
        } catch (IllegalArgumentException exception) {
            throw invalidInput();
        }
    }

    private static List<BusinessHours> weeklyHours(List<CreateAdminPlaceCommand.WeeklyHours> input) {
        if (input == null) {
            throw invalidInput();
        }
        List<BusinessHours> result = new ArrayList<>();
        Set<Integer> days = new HashSet<>();
        for (var row : input) {
            if (row == null || row.dayOfWeek() == null || row.dayOfWeek() < 0 || row.dayOfWeek() > 6
                    || !days.add(row.dayOfWeek()) || row.closed() == null || row.openTime() == null
                    || row.closeTime() == null) {
                throw invalidInput();
            }
            boolean valid = row.closed() ? row.openTime() == 0 && row.closeTime() == 0
                    : validOpenInterval(row.openTime(), row.closeTime());
            if (!valid) {
                throw invalidInput();
            }
            result.add(BusinessHours.builder().dayOfWeek(row.dayOfWeek()).openTime(row.openTime())
                    .closeTime(row.closeTime()).closed(row.closed()).build());
        }
        return result;
    }

    private static List<HoursException> exceptionHours(List<CreateAdminPlaceCommand.ExceptionHours> input) {
        if (input == null) {
            throw invalidInput();
        }
        List<HoursException> result = new ArrayList<>();
        Set<LocalDate> dates = new HashSet<>();
        for (var row : input) {
            if (row == null || row.exceptionDate() == null || row.exceptionDate().getYear() < 1
                    || row.exceptionDate().getYear() > 9999 || !dates.add(row.exceptionDate()) || row.closed() == null) {
                throw invalidInput();
            }
            boolean valid = row.closed() ? row.openTime() == null && row.closeTime() == null
                    : validOpenInterval(row.openTime(), row.closeTime());
            if (!valid) {
                throw invalidInput();
            }
            result.add(HoursException.builder().exceptionDate(row.exceptionDate()).closed(row.closed())
                    .openTime(row.openTime()).closeTime(row.closeTime()).note(normalizedText(row.note())).build());
        }
        return result;
    }

    private static boolean validOpenInterval(Integer open, Integer close) {
        return open != null && close != null && open >= 0 && open < MINUTES_PER_DAY
                && close > open && close <= open + MINUTES_PER_DAY;
    }

    private static String normalizedText(String value) {
        if (value == null) {
            return null;
        }
        if (value.indexOf(0) >= 0) {
            throw invalidInput();
        }
        String text = EDGE_WHITESPACE.matcher(value).replaceAll("");
        return text.isEmpty() ? null : text;
    }

    private static BusinessException invalidInput() {
        return new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
