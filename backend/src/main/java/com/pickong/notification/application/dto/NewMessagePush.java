package com.pickong.notification.application.dto;

import java.util.List;

/**
 * 새 메시지 푸시에 필요한 값 (conversation의 MessageSentEvent에서 옮김).
 *
 * @param groupTitle     그룹 이름. 1:1이면 null
 * @param text           본문. 첨부만 보냈으면 null
 * @param attachment     첨부 종류(IMAGE · PLACE · POST). 없으면 null
 * @param recipientIds   보낼 회원 (보낸 사람 · 차단으로 숨긴 사람 · 대화방 알림을 끈 사람은 이미 빠짐)
 */
public record NewMessagePush(long conversationId, String groupTitle, String senderUsername, String text,
                             String attachment, List<Long> recipientIds) {
}
