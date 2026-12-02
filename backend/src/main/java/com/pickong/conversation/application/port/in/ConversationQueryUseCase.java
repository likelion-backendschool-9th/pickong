package com.pickong.conversation.application.port.in;

import com.pickong.conversation.application.dto.ConversationSummaryResult;
import com.pickong.conversation.application.dto.MessageImageLink;
import com.pickong.conversation.application.dto.MessagePageQuery;
import com.pickong.conversation.application.dto.MessagePageResult;
import java.util.List;

/**
 * 대화 목록 · 상세 · 메시지 내역 · 안 읽은 수. 조회는 읽음 위치를 바꾸지 않습니다(읽음은 {@link MessageUseCase#markRead}).
 */
public interface ConversationQueryUseCase {

    /** 참여 중인 대화방(1:1 · 그룹) 중 내가 볼 수 있는 메시지가 있는 것만, 마지막 메시지가 최근인 순서 */
    List<ConversationSummaryResult> myConversations(long userId);

    /** @throws com.pickong.common.error.BusinessException 404 CONVERSATION_NOT_FOUND — 없거나 참여 중이 아님 */
    ConversationSummaryResult getDetail(long userId, long conversationId);

    /**
     * 메시지 내역 (안내 메시지 포함). 1:1은 내가 참여한 시각 이후, 그룹은 처음부터 지우지 않은 메시지가 보입니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 CONVERSATION_NOT_FOUND — 없거나 참여 중이 아님,
     *         400 INVALID_INPUT — cursor와 after를 함께 보냄
     */
    MessagePageResult messages(long userId, long conversationId, MessagePageQuery query);

    /**
     * 메시지 사진의 서명된 저장소 주소 (common 5.10). 내역과 같은 기준으로 그 메시지를 볼 수 있을 때만 만듭니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 CONVERSATION_NOT_FOUND — 없거나 참여 중이 아님,
     *         404 MESSAGE_NOT_FOUND — 볼 수 없는 메시지이거나 사진이 없음
     */
    MessageImageLink imageUrl(long userId, long conversationId, long messageId);

    /**
     * 그룹 대표 사진의 서명된 저장소 주소. 참여 중인 사람만 받습니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 CONVERSATION_NOT_FOUND — 없거나 참여 중이 아님,
     *         404 GROUP_IMAGE_NOT_FOUND — 사진이 없음(1:1 포함)
     */
    MessageImageLink groupImageUrl(long userId, long conversationId);

    /** 참여 중인 모든 대화방에서 내가 읽지 않은, 다른 사람이 보낸 글 수 (하단바 배지, 안내 메시지는 세지 않음) */
    long unreadCount(long userId);
}
