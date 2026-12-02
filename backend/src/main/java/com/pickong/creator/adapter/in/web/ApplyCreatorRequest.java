package com.pickong.creator.adapter.in.web;

import com.pickong.creator.application.port.in.CreatorUseCase.ApplyCommand;

record ApplyCreatorRequest(String category, String intro, String plan, String channelUrl) {

    static ApplyCreatorRequest parse(String body) {
        var object = CreatorRequestJson.object(body);
        return new ApplyCreatorRequest(CreatorRequestJson.nullableText(object, "category"),
                CreatorRequestJson.nullableText(object, "intro"), CreatorRequestJson.nullableText(object, "plan"),
                CreatorRequestJson.nullableText(object, "channelUrl"));
    }

    ApplyCommand toCommand() {
        return new ApplyCommand(category, intro, plan, channelUrl);
    }
}
