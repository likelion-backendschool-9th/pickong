package com.pickong.conversation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.ConversationSummaryResult;
import com.pickong.conversation.application.dto.MessageImageLink;
import com.pickong.conversation.application.dto.MessagePageQuery;
import com.pickong.conversation.application.dto.MessagePageResult;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.port.in.ConversationQueryUseCase;
import com.pickong.conversation.application.port.out.ConversationPersistencePort;
import com.pickong.conversation.application.port.out.ConversationQueryPort;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.conversation.domain.model.Conversation;
import com.pickong.conversation.domain.model.ConversationMember;
import com.pickong.media.application.dto.PrivateMediaLink;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ConversationQueryService implements ConversationQueryUseCase {

    private final ConversationPersistencePort conversations;
    private final ConversationQueryPort queries;
    private final MediaDownloadUseCase media;

    public ConversationQueryService(ConversationPersistencePort conversations, ConversationQueryPort queries,
                                    MediaDownloadUseCase media) {
        this.conversations = conversations;
        this.queries = queries;
        this.media = media;
    }

    @Override
    public List<ConversationSummaryResult> myConversations(long userId) {
        return queries.findSummaries(userId);
    }

    @Override
    public ConversationSummaryResult getDetail(long userId, long conversationId) {
        return queries.findSummary(userId, conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
    }

    /**
     * 한 개 더 읽어서 다음 페이지가 있는지 봅니다. 결과는 항상 오래된 순입니다.
     * <ul>
     *   <li>cursor(또는 처음): 최신 쪽에서 size개 → 오래된 순으로 뒤집음. 더 있으면 nextCursor = 가장 오래된 id</li>
     *   <li>after: 오래된 쪽에서 size개. 더 있으면 nextCursor = 가장 새 id (다음 after 값)</li>
     * </ul>
     */
    @Override
    public MessagePageResult messages(long userId, long conversationId, MessagePageQuery query) {
        if (query.after() != null && (query.cursor() != null || query.attachment() != null)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        ConversationMember me = conversation.ensureActiveMember(userId);
        // 1:1은 참여 시각 이후, 그룹은 처음부터 (초대된 사람도 이전 대화를 전부 봄)
        OffsetDateTime visibleFrom = conversation.visibleFrom(me);
        int size = query.size();

        if (query.after() != null) {
            List<MessageResult> rows = queries.findMessagesAfter(userId, conversationId, visibleFrom, query.after(), size + 1);
            boolean hasMore = rows.size() > size;
            List<MessageResult> items = hasMore ? rows.subList(0, size) : rows;
            return new MessagePageResult(List.copyOf(items), hasMore ? items.getLast().id() : null);
        }

        List<MessageResult> rows = query.attachment() == null
                ? queries.findMessagesBefore(userId, conversationId, visibleFrom, query.cursor(), size + 1)
                : queries.findAttachmentMessagesBefore(userId, conversationId, visibleFrom, query.attachment(),
                        query.cursor(), size + 1);
        boolean hasMore = rows.size() > size;
        List<MessageResult> items = new ArrayList<>(hasMore ? rows.subList(0, size) : rows);
        Collections.reverse(items);
        return new MessagePageResult(List.copyOf(items), hasMore ? items.getFirst().id() : null);
    }

    /**
     * 참여 확인 → 내역과 같은 기준으로 보이는 메시지인지 · 사진이 있는지 → media가 서명된 주소를 만듦.
     * 나간 사람 · 참여하지 않은 사람은 새 주소를 받을 수 없고, 이미 받은 주소는 서명 시간 안에 만료됩니다.
     */
    @Override
    public MessageImageLink imageUrl(long userId, long conversationId, long messageId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        OffsetDateTime visibleFrom = conversation.visibleFrom(conversation.ensureActiveMember(userId));
        long mediaId = queries.findImageMediaId(userId, conversationId, messageId, visibleFrom)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.MESSAGE_NOT_FOUND));
        PrivateMediaLink link = media.privateDownloadUrl(mediaId);
        return new MessageImageLink(link.url(), link.validFor());
    }

    /** 참여 확인 → 대표 사진 확인 → media가 서명된 주소를 만듦. 나간 사람은 새 주소를 받을 수 없습니다. */
    @Override
    public MessageImageLink groupImageUrl(long userId, long conversationId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        conversation.ensureActiveMember(userId);
        if (conversation.getImageMediaId() == null) {
            throw new BusinessException(ConversationErrorCode.GROUP_IMAGE_NOT_FOUND);
        }
        PrivateMediaLink link = media.privateDownloadUrl(conversation.getImageMediaId());
        return new MessageImageLink(link.url(), link.validFor());
    }

    @Override
    public long unreadCount(long userId) {
        return queries.countUnread(userId);
    }
}
