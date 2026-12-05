package com.pickong.collection.adapter.in.web.request;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import tools.jackson.databind.JsonNode;

final class CollectionPriceJson {
    private CollectionPriceJson() {}

    static Integer read(JsonNode price) {
        if (price == null || price.isNull()) {
            return null;
        }
        if (!price.isIntegralNumber() || !price.canConvertToInt()) {
            throw new BusinessException(CollectionErrorCode.INVALID_COLLECTION_PRICE);
        }
        return price.intValue();
    }
}
