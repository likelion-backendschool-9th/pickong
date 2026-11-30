package com.pickong.place.adapter.in.web.admin;

import com.pickong.place.application.dto.UpdateAdminPlaceCommand;
import tools.jackson.databind.JsonNode;

final class AdminPlaceUpdateRequest {

    private AdminPlaceUpdateRequest() {
    }

    static UpdateAdminPlaceCommand toCommand(JsonNode body) {
        AdminPlaceCreateRequest.requirePlaceObject(body);
        if (body.isEmpty()) {
            throw AdminPlaceCreateRequest.invalidInput();
        }
        for (String field : body.propertyNames()) {
            if (!"mediaId".equals(field) && body.get(field).isNull()) {
                throw AdminPlaceCreateRequest.invalidInput();
            }
        }
        JsonNode media = body.get("mediaId");
        return new UpdateAdminPlaceCommand(AdminPlaceCreateRequest.text(body.get("name")),
                AdminPlaceCreateRequest.text(body.get("address")), AdminPlaceCreateRequest.text(body.get("category")),
                AdminPlaceCreateRequest.number(body.get("lat")), AdminPlaceCreateRequest.number(body.get("lng")),
                body.has("businessHours") ? AdminPlaceCreateRequest.businessHours(body.get("businessHours")) : null,
                body.has("hoursExceptions") ? AdminPlaceCreateRequest.hoursExceptions(body.get("hoursExceptions")) : null,
                media != null, media == null || media.isNull() ? null : AdminPlaceCreateRequest.mediaId(media));
    }
}
