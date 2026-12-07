package com.pickong.creator.adapter.in.web;

import com.pickong.creator.application.port.in.PayoutAccountUseCase.SaveCommand;

record SavePayoutAccountRequest(String bank, String accountNumber, String holder) {

    static SavePayoutAccountRequest parse(String body) {
        var object = CreatorRequestJson.object(body);
        return new SavePayoutAccountRequest(CreatorRequestJson.nullableText(object, "bank"),
                CreatorRequestJson.nullableText(object, "accountNumber"), CreatorRequestJson.nullableText(object, "holder"));
    }

    SaveCommand toCommand() {
        return new SaveCommand(bank, accountNumber, holder);
    }
}
