package com.pickong.collection.application.service;

import com.pickong.user.application.dto.MyProfile;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;

/** 내 컬렉션 응답의 소유자(나) 요약. 로그인한 회원이라 항상 있습니다. */
final class CollectionOwners {

    private CollectionOwners() {
    }

    static UserSummary me(UserQueryUseCase users, Long userId) {
        MyProfile me = users.getMe(userId);
        return new UserSummary(userId, me.publicId(), me.username(), me.name(), me.profileImageUrl());
    }
}
