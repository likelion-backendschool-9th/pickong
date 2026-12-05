package com.pickong.collection.application.dto;

import java.util.List;

public record CollectionPreview(List<CollectionPlaceItem> places, int lockedPlaceCount) {
    public CollectionPreview {
        places = List.copyOf(places);
    }

    public String coverImageUrl() {
        return places.stream().map(CollectionPlaceItem::imageUrl)
                .filter(url -> url != null && !url.isBlank()).findFirst().orElse(null);
    }
}
