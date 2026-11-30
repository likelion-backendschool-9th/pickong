package com.pickong.place.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.dto.AdminMediaId;
import com.pickong.place.application.dto.CreateAdminPlaceCommand;
import com.pickong.place.application.dto.CreateAdminPlaceCommand.ExceptionHours;
import com.pickong.place.application.dto.CreateAdminPlaceCommand.WeeklyHours;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

record AdminPlaceCreateRequest(String name, String address, String category, Double lat, Double lng,
        List<WeeklyHours> businessHours, List<ExceptionHours> hoursExceptions, Long mediaId) {

    private static final Set<String> PLACE_FIELDS = Set.of("name", "address", "category", "lat", "lng",
            "businessHours", "hoursExceptions", "mediaId");
    private static final Set<String> WEEKLY_FIELDS = Set.of("dayOfWeek", "openTime", "closeTime", "closed");
    private static final Set<String> EXCEPTION_FIELDS = Set.of("exceptionDate", "closed", "openTime", "closeTime", "note");
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

    static AdminPlaceCreateRequest from(JsonNode body) {
        requirePlaceObject(body);
        return new AdminPlaceCreateRequest(text(body.get("name")), text(body.get("address")), text(body.get("category")),
                number(body.get("lat")), number(body.get("lng")),
                businessHours(body.get("businessHours")), hoursExceptions(body.get("hoursExceptions")), mediaId(body.get("mediaId")));
    }

    CreateAdminPlaceCommand toCommand() {
        return new CreateAdminPlaceCommand(name, address, category, lat, lng, businessHours, hoursExceptions, mediaId);
    }

    static void requirePlaceObject(JsonNode body) {
        requireObject(body, PLACE_FIELDS);
    }

    static List<WeeklyHours> businessHours(JsonNode node) {
        return array(node, AdminPlaceCreateRequest::weekly);
    }

    static List<ExceptionHours> hoursExceptions(JsonNode node) {
        return array(node, AdminPlaceCreateRequest::exception);
    }

    static Long mediaId(JsonNode node) {
        return node == null ? null : AdminMediaId.parse(text(node));
    }

    private static WeeklyHours weekly(JsonNode row) {
        requireObject(row, WEEKLY_FIELDS);
        return new WeeklyHours(integer(row.get("dayOfWeek")), integer(row.get("openTime")), integer(row.get("closeTime")),
                closed(row.get("closed")));
    }

    private static ExceptionHours exception(JsonNode row) {
        requireObject(row, EXCEPTION_FIELDS);
        return new ExceptionHours(date(row.get("exceptionDate")), closed(row.get("closed")),
                integer(row.get("openTime")), integer(row.get("closeTime")), text(row.get("note")));
    }

    private static void requireObject(JsonNode node, Set<String> fields) {
        if (node == null || !node.isObject() || !fields.containsAll(node.propertyNames())) {
            throw invalidInput();
        }
    }

    private static <T> List<T> array(JsonNode node, Function<JsonNode, T> readRow) {
        if (node == null) {
            return List.of();
        }
        if (!node.isArray()) {
            throw invalidInput();
        }
        List<T> rows = new ArrayList<>();
        for (JsonNode row : node) {
            rows.add(readRow.apply(row));
        }
        return rows;
    }

    static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw invalidInput();
        }
        return node.asString();
    }

    static Double number(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isNumber()) {
            throw invalidInput();
        }
        return node.doubleValue();
    }

    private static Integer integer(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw invalidInput();
        }
        return node.intValue();
    }

    private static Boolean closed(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isBoolean()) {
            throw invalidInput();
        }
        return node.booleanValue();
    }

    private static LocalDate date(JsonNode node) {
        String text = text(node);
        if (text == null || !DATE.matcher(text).matches() || text.startsWith("0000-")) {
            throw invalidInput();
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            throw invalidInput();
        }
    }

    static BusinessException invalidInput() {
        return new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
