package com.pickong.conversation.domain.event;

import com.pickong.conversation.domain.vo.AttachmentType;
import java.util.List;

/**
 * 회원이 보낸 메시지를 저장했습니다(안내 메시지는 아님). 커밋 후에 notification이 받아 푸시를 보냅니다 (#383, common 5.20).
 * 받을 사람이 없으면(모두 알림을 껐거나 숨김) 발행하지 않습니다.
 *
 * @param groupTitle       그룹 이름. 1:1이면 null
 * @param senderUsername   보낸 사람 아이디
 * @param text             본문. 첨부만 보냈으면 null
 * @param attachment       첨부 종류. 없으면 null
 * @param pushRecipientIds 푸시를 받을 회원: 새 메시지를 받는 회원 중 보낸 사람 · 차단으로 숨긴 사람 · 대화방 알림을 끈 사람을 뺌
 */
public record MessageSentEvent(long conversationId, String groupTitle, String senderUsername, String text,
                               AttachmentType attachment, List<Long> pushRecipientIds) {
}
