package com.pickong.collection.adapter.in.web.request;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.pickong.collection.application.dto.CollectionPriceUpdate;
import com.pickong.collection.application.dto.UpdateCollectionCommand;
import java.util.List;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

public final class UpdateCollectionRequest {
    @Setter private Boolean isListed;
    @Setter private String title;
    @Setter private String description;
    @Setter private String visibility;
    @Setter private String pinColor;
    @Setter private String pinIcon;
    @Setter private List<String> removePlaceIds;
    @Setter private String saleStatus;
    private JsonNode price;
    private boolean priceProvided;

    @JsonSetter("price")
    public void setPrice(JsonNode value) {
        priceProvided = true;
        price = value;
    }

    public UpdateCollectionCommand toCommand(long userId, String collectionId) {
        CollectionPriceUpdate priceUpdate = priceProvided
                ? CollectionPriceUpdate.fromProvided(CollectionPriceJson.read(price)) : CollectionPriceUpdate.keep();
        return new UpdateCollectionCommand(userId, collectionId, isListed, title, description, visibility,
                pinColor, pinIcon, priceUpdate, saleStatus, removePlaceIds);
    }
}
