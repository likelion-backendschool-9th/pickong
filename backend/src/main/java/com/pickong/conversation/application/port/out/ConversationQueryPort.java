package com.pickong.conversation.application.port.out;

import com.pickong.conversation.application.dto.ConversationSummaryResult;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.PostViewers;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.domain.vo.AttachmentType;
import com.pickong.conversation.domain.vo.SystemEvent;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 대화 화면 조회. 상대 · 참여자 · 보낸 사람 정보를 위해 users를 읽기만 합니다(JOIN, blueprint 6.1).
 * 볼 수 있는 메시지: 지우지 않았고, 1:1은 참여 시각 이후(그룹은 처음부터). {@code visibleFrom}이 null이면 처음부터입니다.
 */
public interface ConversationQueryPort {

    /** 참여 중인 대화방(1:1 · 그룹) 중 볼 수 있는 메시지가 있는 것, 마지막 메시지 id 내림차순 */
    List<ConversationSummaryResult> findSummaries(long userId);

    /** 참여 중인 대화방 하나. 메시지가 없어도 돌려줍니다. */
    Optional<ConversationSummaryResult> findSummary(long userId, long conversationId);

    long countUnread(long userId);

    /** {@code beforeId}보다 오래된 메시지(null이면 최신부터)를 id 내림차순으로 최대 {@code limit}개 */
    List<MessageResult> findMessagesBefore(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                           Long beforeId, int limit);

    /**
     * {@link #findMessagesBefore}와 같은 기준으로, 그 첨부가 붙은 메시지만. 장소는 지금 보여 줄 수 있는 장소(지움 · 비공개 제외)만
     *
     * @param attachment IMAGE · PLACE (공유한 사진 · 장소 모아 보기)
     */
    List<MessageResult> findAttachmentMessagesBefore(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                                     AttachmentType attachment, Long beforeId, int limit);

    /** {@code afterId}보다 새 메시지를 id 오름차순으로 최대 {@code limit}개 */
    List<MessageResult> findMessagesAfter(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                          long afterId, int limit);

    /**
     * 볼 수 있는 메시지에 붙은 사진(media_files.id). 볼 수 없는 메시지이거나 사진이 없으면 빈 값
     *
     * @param viewerId    보는 사람 (차단한 뒤의 차단 상대 사진은 볼 수 없음, #256)
     * @param visibleFrom 1:1은 참여 시각, 그룹은 null(처음부터) — 내역과 같은 기준
     */
    Optional<Long> findImageMediaId(long viewerId, long conversationId, long messageId, OffsetDateTime visibleFrom);

    /**
     * 메시지에 붙일 수 있는 장소의 공개 id → 내부 id (#236). 지워지지 않은 공개 장소만.
     * places는 place 모듈 테이블이라 조회 어댑터의 읽기 전용 SQL입니다 (blueprint 6.1)
     */
    Optional<Long> findShareablePlaceId(UUID placePublicId);

    /**
     * 회원마다 그 게시물을 지금 어떻게 보는지 (#241). 게시물 상세와 같은 기준(Feed.ensureReadable): 지우지 않았고,
     * 작성자 본인이거나, 작성자와 차단 사이가 아니고 숨김이 아니면서 공개 범위 안(팔로워 공개는 작성자를 팔로우할 때)
     *
     * @param userIds 확인할 회원 내부 id
     * @return userIds 중 볼 수 있는 회원과 작성자와 차단 사이인 회원
     */
    PostViewers findPostViewers(long feedId, Collection<Long> userIds);

    /** 실시간으로 보낼 메시지 (보낸 사람 공개 id 포함). 게시물 카드는 보낸 사람 기준입니다 */
    Optional<SentMessage> findSentMessage(long messageId);

    /** 회원 공개 id (users.public_id) */
    Optional<UUID> findUserPublicId(long userId);

    /** 안내 메시지에 남길 회원 (공개 id · 지금 아이디). 받은 순서대로, 없는 회원은 뺍니다. */
    List<SystemEvent.Participant> findParticipants(List<Long> userIds);
}
