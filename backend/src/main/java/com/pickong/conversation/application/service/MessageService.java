package com.pickong.conversation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.ReadReceipt;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.application.port.in.MessageUseCase;
import com.pickong.conversation.application.port.out.ConversationPersistencePort;
import com.pickong.conversation.application.port.out.ConversationQueryPort;
import com.pickong.conversation.application.port.out.MessagePersistencePort;
import com.pickong.conversation.application.port.out.MessagePersistencePort.StoredMessage;
import com.pickong.conversation.application.port.out.MessagePushPort;
import com.pickong.conversation.domain.ConversationErrorCode;
import com.pickong.conversation.domain.event.MessageSentEvent;
import com.pickong.conversation.domain.model.Conversation;
import com.pickong.conversation.domain.model.ConversationMember;
import com.pickong.conversation.domain.model.Message;
import com.pickong.conversation.domain.vo.MessageAttachment;
import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메시지 보내기 · 읽음 (blueprint 5.4.4). 실시간 전달은 MessagePushPort가 커밋 후에 합니다.
 * <p>차단(#256, {@link ChatBlocks}): 1:1에서 내가 차단했으면 보내지 못합니다(409). 그 밖에는 보내기를 막지 않고, 보낸 사람과
 * 차단 사이(누가 차단했든)인 참여자에게는 그 메시지를 숨깁니다(전달하지 않고 내역에도 없음, 1:1 · 그룹 같음). 숨긴 것은 메시지에
 * 남기므로 차단을 풀어도 계속 보이지 않습니다. 보낸 사람에게는 평소처럼 보이고 상대의 '안 읽음'도 그대로 남습니다.
 */
@Service
@Transactional
public class MessageService implements MessageUseCase {

    private final ConversationPersistencePort conversations;
    private final MessagePersistencePort messages;
    private final ConversationQueryPort queries;
    private final MessagePushPort push;
    private final MediaAttachmentUseCase media;
    private final FeedAccessQueryUseCase feeds;
    private final RelationQueryUseCase relations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public MessageService(ConversationPersistencePort conversations, MessagePersistencePort messages,
                          ConversationQueryPort queries, MessagePushPort push, MediaAttachmentUseCase media,
                          FeedAccessQueryUseCase feeds, RelationQueryUseCase relations,
                          ApplicationEventPublisher events, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.queries = queries;
        this.push = push;
        this.media = media;
        this.feeds = feeds;
        this.relations = relations;
        this.events = events;
        this.clock = clock;
    }

    /**
     * 본문 확인(domain) → 대화방 행 잠금 → 시각 정하기 → 참여 확인 → 같은 clientMessageId 확인 → (1:1) 차단 확인
     * → 첨부 확인(사진 · 장소 · 게시물)
     * → (1:1) 나간 상대 다시 참여 → 저장 · 대화방 시각 갱신 · 보낸 사람 읽음 위치 → 커밋 후 전달.
     * <p>잠금 덕분에 같은 대화방의 메시지는 id 순서대로 커밋되고, 같은 clientMessageId 두 개가 동시에 와도 하나만 저장됩니다.
     * 시각을 잠근 뒤에 정해서 id가 큰 메시지가 시각이 더 이르지 않게 합니다. 다시 참여 · 나가기도 같은 잠금을 거치므로,
     * '참여 시각 이후의 메시지만 보임' 경계가 메시지 순서와 어긋나지 않습니다.
     */
    @Override
    public void send(SendMessageCommand command) {
        Message.validateBody(command.text(), command.hasAttachment());

        Conversation conversation = conversations.findByIdForUpdate(command.conversationId())
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        OffsetDateTime now = OffsetDateTime.now(clock);
        ConversationMember sender = conversation.ensureActiveMember(command.senderId());

        Optional<StoredMessage> existing = messages.findBySenderAndClientMessageId(command.senderId(), command.clientMessageId());
        if (existing.isPresent()) {
            if (existing.get().conversationId() != command.conversationId()) {
                // 다른 대화방에서 이미 쓴 clientMessageId (프론트 오류)
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            push.resendToSender(withPostViewers(loadSent(existing.get().id()), List.of(command.senderId())));
            return;
        }

        // 이미 저장된 메시지를 다시 보내 주는 것은 위에서 끝나므로, 차단은 새로 저장할 메시지에만 적용됨
        conversation.directPartnerOf(command.senderId())
                .ifPresent(partner -> ChatBlocks.ensureNotBlockedByMe(relations, command.senderId(), partner));
        Set<Long> hiddenFrom = blockedMembers(conversation, command.senderId());

        // 다시 보내기는 위에서 끝나므로, 여기 오는 첨부는 처음 보내는 것 (사진이 이미 다른 메시지에 있으면 409)
        MessageAttachment attachment = attachment(command);

        // 숨기는 상대는 1:1에서 나갔어도 다시 참여시키지 않음 (상대에게 대화방이 다시 나타나지 않게)
        for (ConversationMember left : conversation.membersToRejoinOnNewMessage()) {
            if (!hiddenFrom.contains(left.getUserId())) {
                conversations.rejoin(left.getId(), now);
            }
        }
        long id = messages.save(Message.write(command.conversationId(), command.senderId(), command.clientMessageId(),
                command.text(), attachment, now));
        if (!hiddenFrom.isEmpty()) {
            messages.hideFrom(id, hiddenFrom);
        }
        conversations.touch(conversation.getId(), now);
        conversations.advanceLastRead(sender.getId(), id);

        Collection<Long> recipients = conversation.recipientsOfNewMessage().stream()
                .filter(userId -> !hiddenFrom.contains(userId)).toList();
        SentMessage sent = withPostViewers(loadSent(id), recipients);
        push.pushMessage(recipients, sent);
        publishSent(conversation, sent, hiddenFrom);
    }

    /** 기기 푸시는 notification이 커밋 후에 보냅니다 (#383). 받을 사람이 없으면 발행하지 않습니다 */
    private void publishSent(Conversation conversation, SentMessage sent, Set<Long> hiddenFrom) {
        List<Long> pushTo = conversation.pushRecipientsOfNewMessage(sent.senderId()).stream()
                .filter(userId -> !hiddenFrom.contains(userId)).toList();
        if (pushTo.isEmpty()) {
            return;
        }
        MessageResult m = sent.message();
        events.publishEvent(new MessageSentEvent(conversation.getId(),
                conversation.isDirect() ? null : conversation.getTitle(), m.sender().username(), m.text(),
                m.attachment(), pushTo));
    }

    /**
     * 참여 확인 → 읽을 메시지 정하기(보낸 값 또는 마지막 메시지) → 앞으로 갈 때만 저장 → 실제로 옮겼으면 커밋 후 READ_UPDATED.
     * 동시에 들어온 요청끼리 뒤로 가지 않는 것은 저장소의 조건부 UPDATE가 보장합니다.
     */
    @Override
    public void markRead(long userId, long conversationId, Long lastReadMessageId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.CONVERSATION_NOT_FOUND));
        ConversationMember me = conversation.ensureActiveMember(userId);
        OffsetDateTime visibleFrom = conversation.visibleFrom(me);

        Long target = lastReadMessageId;
        if (target == null) {
            target = messages.findLatestVisibleId(conversationId, visibleFrom, userId).orElse(null);
            if (target == null) {
                return;
            }
        } else if (!messages.existsVisible(conversationId, target, visibleFrom, userId)) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_NOT_FOUND);
        }

        long readTo = target;
        if (me.readUpTo(readTo) != me && conversations.advanceLastRead(me.getId(), readTo)) {
            queries.findUserPublicId(userId).ifPresent(publicId -> push.pushRead(conversation.activeMemberIds(),
                    new ReadReceipt(conversationId, publicId, readTo)));
        }
    }

    /**
     * 이 메시지를 숨길 참여자: 보낸 사람과 차단 사이(양방향)인 참여자 (#256). 나간 참여자도 넣어서, 그룹에 다시 들어오거나 1:1에
     * 다시 참여해도 보이지 않게 합니다. 1:1에서 내가 차단한 경우는 위에서 막았으므로 여기서는 상대가 나를 차단한 경우만 남습니다.
     */
    private Set<Long> blockedMembers(Conversation conversation, long senderId) {
        Set<Long> blocked = new HashSet<>(relations.blockedUserIds(senderId));
        if (blocked.isEmpty()) {
            return Set.of();
        }
        Set<Long> members = new HashSet<>();
        for (ConversationMember member : conversation.getMembers()) {
            if (member.getUserId() != senderId && blocked.contains(member.getUserId())) {
                members.add(member.getUserId());
            }
        }
        return members;
    }

    /** 첨부를 확인하고 내부 id로 바꿉니다. 없으면 null */
    private MessageAttachment attachment(SendMessageCommand command) {
        if (command.imageMediaId() != null) {
            ensureImageAttachable(command.senderId(), command.imageMediaId());
            return MessageAttachment.image(command.imageMediaId());
        }
        if (command.placeId() != null) {
            return MessageAttachment.place(queries.findShareablePlaceId(command.placeId())
                    .orElseThrow(() -> new BusinessException(ConversationErrorCode.PLACE_NOT_FOUND)));
        }
        if (command.postId() != null) {
            // 1. 공개 id → 내부 id (#200) → 2. 보내는 사람이 볼 수 있는 게시물만. 판단은 feed의 상세 조회와 같은 기준(Feed.ensureReadable)
            //    없는 게시물과 볼 수 없는 게시물은 같은 POST_NOT_FOUND
            long feedId = postIdOf(command.postId());
            if (!feeds.isReadableBy(feedId, command.senderId())) {
                throw new BusinessException(ConversationErrorCode.POST_NOT_FOUND);
            }
            return MessageAttachment.post(feedId);
        }
        return null;
    }

    /**
     * 게시물 첨부면 받는 사람(보낸 사람 포함) 중 그 게시물을 볼 수 있는 사람을 정합니다(#241).
     * 볼 수 없는 사람은 작성자만 있는 카드를 받습니다. 게시물이 아니면 그대로입니다.
     */
    private SentMessage withPostViewers(SentMessage sent, Collection<Long> recipients) {
        Long feedId = sent.sharedFeedId();
        if (feedId == null) {
            return sent;
        }
        Set<Long> userIds = new HashSet<>(recipients);
        userIds.add(sent.senderId());
        return sent.withPostViewers(queries.findPostViewers(feedId, userIds));
    }

    /**
     * media: 내 사진 · 업로드 확인 끝 · 채팅용(MESSAGE)인지, 사진 행 잠금 → 다른 메시지에 이미 보낸 사진이면 409.
     * 사진 행 잠금이 이 트랜잭션 끝까지 유지되므로 같은 사진을 동시에 보내도 뒤 요청은 '이미 보낸 사진'에 걸립니다
     * (UNIQUE(attachment_media_id)가 한 번 더 막음). 대화방 행 → 사진 행 순서로만 잠가 교착이 생기지 않습니다.
     */
    private void ensureImageAttachable(long senderId, long mediaId) {
        media.ensureAttachableToMessage(senderId, mediaId);
        if (messages.existsByImageMediaId(mediaId)) {
            throw new BusinessException(ConversationErrorCode.MESSAGE_IMAGE_IN_USE);
        }
    }

    private SentMessage loadSent(long messageId) {
        return queries.findSentMessage(messageId)
                .orElseThrow(() -> new IllegalStateException("방금 저장한 메시지를 읽지 못했습니다: " + messageId));
    }

    /**
     * 게시물 공개 id → 내부 id. 없으면 채팅의 POST_NOT_FOUND (#200)
     * findIdOf는 "없는 게시물"만 빈 값으로 주고 그 밖의 오류는 그대로 던져서, 다른 오류가 POST_NOT_FOUND로 가려지지 않음 (#302 리뷰)
     */
    private long postIdOf(java.util.UUID publicId) {
        return feeds.findIdOf(publicId.toString())
                .orElseThrow(() -> new BusinessException(ConversationErrorCode.POST_NOT_FOUND));
    }
}
