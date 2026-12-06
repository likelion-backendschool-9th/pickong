package com.pickong.conversation.application.dto;

import com.pickong.conversation.domain.vo.ConversationType;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 대화 목록 · 상세 한 건 (1:1과 그룹).
 *
 * @param title       그룹 이름. 1:1은 null
 * @param imageMediaId 그룹 대표 사진(media_files.id). 없거나 1:1이면 null
 * @param partner     1:1 상대. 그룹은 null
 * @param members     그룹의 참여 중인 사람(나 포함, 들어온 순). 1:1은 빈 목록
 * @param memberCount 참여 중인 사람 수 (1:1은 2)
 * @param lastMessage 내가 볼 수 있는 마지막 메시지(안내 메시지 포함). 없으면 null
 * @param unreadCount 내가 아직 읽지 않은, 다른 사람이 보낸 글 수 (안내 메시지는 세지 않음)
 * @param readPositions 참여 중인 사람(나 포함)의 읽음 위치. 나간 사람은 빠짐
 * @param muted       내 알림 끄기
 * @param blockedByMe 1:1 상대를 내가 차단했는지 (#256). 그룹과, 상대가 나를 차단한 경우는 false
 * @param updatedAt   마지막 메시지 시각. 메시지가 없으면 내가 참여한 시각
 */
public record ConversationSummaryResult(long id, ConversationType type, String title, Long imageMediaId,
                                        ConversationPartner partner,
                                        List<GroupMemberResult> members, int memberCount, MessageResult lastMessage,
                                        long unreadCount, List<ReadPosition> readPositions, boolean muted,
                                        boolean blockedByMe,
                                        OffsetDateTime createdAt, OffsetDateTime updatedAt) {
}
