package com.pickong.creator.adapter.in.web;

import com.pickong.creator.application.dto.MyCreatorStatus;
import java.math.BigDecimal;
import java.util.List;

public record MyCreatorResponse(String status, CreatorApplicationResponse application,
        List<CreatorApplicationResponse> history, Void account, BigDecimal feeRate) {

    static MyCreatorResponse from(MyCreatorStatus view) {
        var latest = view.application() == null ? null : CreatorApplicationResponse.from(view.application());
        return new MyCreatorResponse(view.status(), latest,
                view.history().stream().map(CreatorApplicationResponse::from).toList(), null, view.feeRate());
    }
}
