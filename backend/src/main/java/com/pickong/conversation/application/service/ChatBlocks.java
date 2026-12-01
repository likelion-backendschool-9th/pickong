package com.pickong.conversation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.domain.UserErrorCode;
import java.util.Optional;

/**
 * 채팅의 차단 확인 (#256). 차단 효과는 양방향이지만, 알리는 방식은 누가 차단했는지에 따라 다릅니다(팔로우와 같은 규칙).
 * <ul>
 *   <li>내가 차단함: 409 CANNOT_CHAT_BLOCKED (차단 해제 안내)</li>
 *   <li>상대가 나를 차단함: 새 1:1 · 초대는 없는 회원처럼 404 USER_NOT_FOUND. 이미 있는 1:1에서 보내기는 평소처럼 되지만
 *       상대에게는 숨김</li>
 * </ul>
 * 보낸 메시지는 보낸 사람과 차단 사이(양방향)인 참여자에게 숨깁니다(1:1 · 그룹 같음, MessageService). 보낼 때 남기므로 차단을
 * 풀어도 그대로입니다. 그룹 만들기 · 초대는 초대하는 사람과 초대받는 사람 사이만 봅니다.
 */
final class ChatBlocks {

    private ChatBlocks() {
    }

    /** 새 1:1 열기 · 그룹 초대에서 막을 오류. 차단 사이가 아니면 빈 값 */
    static Optional<BusinessException> reachRefusal(RelationQueryUseCase relations, long me, long other) {
        if (relations.hasBlocked(me, other)) {
            return Optional.of(new BusinessException(ConversationErrorCode.CANNOT_CHAT_BLOCKED));
        }
        if (relations.hasBlocked(other, me)) {
            return Optional.of(new BusinessException(UserErrorCode.USER_NOT_FOUND));
        }
        return Optional.empty();
    }

    /** 그룹 만들기 · 초대: 초대받는 사람마다 확인합니다. */
    static void ensureReachable(RelationQueryUseCase relations, long me, Iterable<Long> others) {
        for (Long other : others) {
            Optional<BusinessException> refusal = reachRefusal(relations, me, other);
            if (refusal.isPresent()) {
                throw refusal.get();
            }
        }
    }

    /** 이미 있는 1:1에서 보내기: 내가 차단했으면 409. 상대가 나를 차단한 경우는 막지 않음(보낸 메시지를 상대에게 숨김) */
    static void ensureNotBlockedByMe(RelationQueryUseCase relations, long me, long partner) {
        if (relations.hasBlocked(me, partner)) {
            throw new BusinessException(ConversationErrorCode.CANNOT_CHAT_BLOCKED);
        }
    }
}
