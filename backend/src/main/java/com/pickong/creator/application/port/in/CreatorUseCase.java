package com.pickong.creator.application.port.in;

import com.pickong.creator.application.dto.CreatorApplicationView;
import com.pickong.creator.application.dto.MyCreatorStatus;

public interface CreatorUseCase {

    CreatorApplicationView apply(long userId, ApplyCommand command);

    MyCreatorStatus myStatus(long userId);

    /** 회원의 탈퇴 완료 트랜잭션에서 호출합니다. */
    void redactWithdrawnMember(long userId);

    record ApplyCommand(String category, String intro, String plan, String channelUrl) {
    }
}
