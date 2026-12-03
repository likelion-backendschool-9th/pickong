package com.pickong.place.application.dto;

import java.util.UUID;

public record SubmitPlaceCommand(long submitterUserId, UUID sourcePlaceId, String name, String category,
                                 String description) {
}
