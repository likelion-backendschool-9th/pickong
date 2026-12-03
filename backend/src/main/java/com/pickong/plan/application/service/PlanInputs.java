package com.pickong.plan.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.plan.domain.PlanErrorCode;
import com.pickong.plan.domain.vo.PlanStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** 화면이 보낸 문자열 값을 확인 · 변환합니다. 형식이 틀리면 각 오류 코드로 거절합니다. */
final class PlanInputs {

    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final Pattern DIGITS = Pattern.compile("\\d{1,18}");
    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private PlanInputs() {
    }

    /** 일정 공개 id. 형식이 틀리면 없는 일정과 같이 404입니다. */
    static UUID planId(String value) {
        return uuid(value).orElseThrow(() -> new BusinessException(PlanErrorCode.PLAN_NOT_FOUND));
    }

    static LocalDate date(String value) {
        if (value == null) {
            throw new BusinessException(PlanErrorCode.INVALID_PLAN_DATE);
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new BusinessException(PlanErrorCode.INVALID_PLAN_DATE);
        }
    }

    /** HH:mm 또는 null(빈 문자열 포함) */
    static LocalTime fixedTime(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        if (!TIME.matcher(value).matches()) {
            throw new BusinessException(PlanErrorCode.INVALID_FIXED_TIME);
        }
        return LocalTime.parse(value, TIME_FORMAT);
    }

    static PlanStatus status(String value) {
        if ("PLANNING".equals(value)) {
            return PlanStatus.PLANNING;
        }
        if ("UPCOMING".equals(value)) {
            return PlanStatus.UPCOMING;
        }
        throw new BusinessException(PlanErrorCode.INVALID_PLAN_STATUS);
    }

    /** 이미 있는 항목의 id. 새로 넣은 곳(화면의 tmp-…)처럼 숫자가 아니면 null */
    static Long existingItemId(String value) {
        return value != null && DIGITS.matcher(value).matches() ? Long.valueOf(value) : null;
    }

    /** 방문 기록에서 보낸 항목 id. 숫자가 아니면 이 일정의 항목이 아니므로 거절합니다. */
    static List<Long> itemIds(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().map(value -> {
            Long id = existingItemId(value);
            if (id == null) {
                throw new BusinessException(PlanErrorCode.PLAN_ITEM_NOT_FOUND);
            }
            return id;
        }).toList();
    }

    /** 장소 공개 id. 없으면 400, 형식이 틀리면 없는 장소와 같이 404(PlaceLinkUseCase와 같은 코드)입니다. */
    static UUID placeId(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(PlanErrorCode.PLAN_PLACE_REQUIRED);
        }
        return uuid(value).orElseThrow(() -> new BusinessException(PlanErrorCode.PLACE_NOT_FOUND));
    }

    private static Optional<UUID> uuid(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
