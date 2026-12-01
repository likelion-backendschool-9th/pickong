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
 *   <li>상대가 나를 차단함: 새 1:1 · 초대는 없는 회원처럼 404 USER_NOT_FOUND, 이미 있는 1:1에서 보내기는 이유를 밝히지 않는
 *       403 MESSAGE_NOT_ALLOWED (내역이 보이는 대화방이라 404는 어색함)</li>
 * </ul>
 * 그룹 안에서 보내기 · 받기는 막지 않습니다. 그룹은 초대하는 사람과 초대받는 사람 사이만 봅니다.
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

    /** 이미 있는 1:1에서 보내기 */
    static void ensureCanSend(RelationQueryUseCase relations, long me, long partner) {
        if (relations.hasBlocked(me, partner)) {
            throw new BusinessException(ConversationErrorCode.CANNOT_CHAT_BLOCKED);
        }
        if (relations.hasBlocked(partner, me)) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_NOT_ALLOWED);
        }
    }
}
