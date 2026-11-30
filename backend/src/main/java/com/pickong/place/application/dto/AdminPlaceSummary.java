package com.pickong.place.application.dto;

import java.util.UUID;

public record AdminPlaceSummary(UUID id, String name, String address, String category, String sourceType, String imageUrl) {
}
