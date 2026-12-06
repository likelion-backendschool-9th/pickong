package com.pickong.conversation.application.dto;

import java.util.UUID;

/**
 * 참여 중인 사람의 읽음 위치. 프론트는 메시지마다 "아직 안 읽은 사람 수"를 계산합니다(보낸 사람 제외).
 *
 * @param publicId          회원 공개 id
 * @param lastReadMessageId 여기까지 읽음. 아직 아무것도 읽지 않았으면 null
 */
public record ReadPosition(UUID publicId, Long lastReadMessageId) {
}
