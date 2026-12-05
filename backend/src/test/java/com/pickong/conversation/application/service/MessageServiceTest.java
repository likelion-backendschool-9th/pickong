package com.pickong.conversation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.conversation.application.dto.ConversationPartner;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.PostViewers;
import com.pickong.conversation.application.dto.ReadReceipt;
import com.pickong.conversation.application.dto.SendMessageCommand;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.application.dto.SharedPost;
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
import com.pickong.conversation.domain.vo.AttachmentType;
import com.pickong.conversation.domain.vo.ConversationType;
import com.pickong.conversation.domain.vo.MessageType;
import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class MessageServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-28T03:00:00Z");
    private static final long CONVERSATION = 50;
    private static final long ME = 1;
    private static final long PARTNER = 2;
    private static final UUID CLIENT_ID = UUID.randomUUID();

    private final ConversationPersistencePort conversations = mock(ConversationPersistencePort.class);
    private final MessagePersistencePort messages = mock(MessagePersistencePort.class);
    private final ConversationQueryPort queries = mock(ConversationQueryPort.class);
    private final MessagePushPort push = mock(MessagePushPort.class);
    private final MediaAttachmentUseCase media = mock(MediaAttachmentUseCase.class);
    private final FeedAccessQueryUseCase feeds = mock(FeedAccessQueryUseCase.class);
    private final RelationQueryUseCase relations = mock(RelationQueryUseCase.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    // 게시물 77의 공개 id (#200)
    private static final UUID POST_77 = UUID.fromString("00000000-0000-0000-0000-000000000077");
    private final MessageService service = new MessageService(conversations, messages, queries, push, media, feeds,
            relations, events, Clock.fixed(NOW.toInstant(), ZoneOffset.UTC));

    @Test
    @DisplayName("보내기: 잠금 → 저장 → 대화방 시각 · 내 읽음 위치 → 참여자 전원에게 전달")
    void send() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        var order = inOrder(conversations, messages, push);
        order.verify(conversations).findByIdForUpdate(CONVERSATION);
        order.verify(messages).save(any());
        order.verify(conversations).touch(CONVERSATION, NOW);
        order.verify(conversations).advanceLastRead(10, 900);
        order.verify(push).pushMessage(List.of(ME, PARTNER), sent);
        verify(conversations, never()).rejoin(anyLong(), any());
    }

    @Test
    @DisplayName("메시지 시각은 대화방을 잠근 뒤에 정한다 (id가 큰 메시지가 시각이 더 이르지 않게)")
    void timeIsTakenAfterLock() {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(NOW.toInstant());
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        MessageService withClock = new MessageService(conversations, messages, queries, push, media, feeds, relations,
                events, clock);
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        withClock.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        var order = inOrder(conversations, clock);
        order.verify(conversations).findByIdForUpdate(CONVERSATION);
        order.verify(clock).instant();
    }

    @Test
    @DisplayName("1:1에서 나간 상대는 저장 전에 다시 참여시키고 받는 사람에 넣는다")
    void rejoinsLeftPartner() {
        direct(member(10, ME, null), member(11, PARTNER, NOW.minusDays(1)));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "다시 볼래?"));

        var order = inOrder(conversations, messages);
        order.verify(conversations).rejoin(11, NOW);
        order.verify(messages).save(any());
        verify(push).pushMessage(eq(List.of(ME, PARTNER)), any());
    }

    @Test
    @DisplayName("같은 clientMessageId로 다시 오면 저장하지 않고 보낸 사람에게만 다시 확인")
    void duplicateIsResentToSenderOnly() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.of(new StoredMessage(900, CONVERSATION)));
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(push).resendToSender(sent);
        verify(push, never()).pushMessage(any(), any());
        verify(messages, never()).save(any());
    }

    @Test
    @DisplayName("1:1 차단: 내가 차단했으면 409 CANNOT_CHAT_BLOCKED, 저장 · 다시 참여 · 전달 없음")
    void blockedByMe() {
        direct(member(10, ME, null), member(11, PARTNER, NOW.minusDays(1)));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(relations.hasBlocked(ME, PARTNER)).thenReturn(true);

        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.CANNOT_CHAT_BLOCKED);
        verify(messages, never()).save(any());
        verify(conversations, never()).rejoin(anyLong(), any());
        verifyNoInteractions(push, media, feeds);
    }

    @Test
    @DisplayName("1:1에서 상대가 나를 차단했으면 보내기는 되지만 상대에게 숨기고 나에게만 전달 · 나간 상대는 다시 참여시키지 않음")
    void blockedByPartnerIsHidden() {
        direct(member(10, ME, null), member(11, PARTNER, NOW.minusDays(1)));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(relations.blockedUserIds(ME)).thenReturn(List.of(PARTNER));
        when(messages.save(any())).thenReturn(900L);
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(messages).hideFrom(900, Set.of(PARTNER));
        verify(conversations, never()).rejoin(anyLong(), any());
        verify(conversations).advanceLastRead(10, 900);
        verify(push).pushMessage(List.of(ME), sent);
    }

    @Test
    @DisplayName("차단 사이가 아니면 숨기지 않는다")
    void notBlockedIsNotHidden() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(messages, never()).hideFrom(anyLong(), any());
        verify(push).pushMessage(eq(List.of(ME, PARTNER)), any());
    }

    @Test
    @DisplayName("차단 전에 저장된 메시지를 같은 clientMessageId로 다시 보내면 차단과 관계없이 보낸 사람에게 다시 확인")
    void duplicateIsResentEvenIfBlocked() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(relations.hasBlocked(PARTNER, ME)).thenReturn(true);
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.of(new StoredMessage(900, CONVERSATION)));
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(push).resendToSender(sent);
        verify(messages, never()).save(any());
    }

    @Test
    @DisplayName("그룹: 차단 사이여도 보낼 수 있고, 보낸 사람과 차단 사이인 참여자에게는 숨기고 전달하지 않는다 (참여자가 아닌 차단 상대는 무관)")
    void groupSkipsBlockedRecipients() {
        Conversation group = Conversation.builder().id(CONVERSATION).type(ConversationType.GROUP).title("그룹")
                .members(List.of(member(10, ME, null), member(11, PARTNER, null), member(12, 3, null))).build();
        when(conversations.findByIdForUpdate(CONVERSATION)).thenReturn(Optional.of(group));
        when(relations.hasBlocked(anyLong(), anyLong())).thenReturn(true);
        when(relations.blockedUserIds(ME)).thenReturn(List.of(PARTNER, 99L));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(messages).save(any());
        verify(messages).hideFrom(900, Set.of(PARTNER));
        verify(push).pushMessage(List.of(ME, 3L), sent);
        verify(relations, never()).hasBlocked(anyLong(), anyLong());
    }

    @Test
    @DisplayName("푸시(#383): 1:1이면 그룹 이름 없이 보낸 사람 아이디 · 본문과 함께 상대에게만 MessageSentEvent")
    void publishesSentEventForDirect() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(events).publishEvent(new MessageSentEvent(CONVERSATION, null, "me", "안녕", null, List.of(PARTNER)));
    }

    @Test
    @DisplayName("푸시(#383): 그룹은 그룹 이름을 싣고, 대화방 알림을 끈 회원 · 차단으로 숨긴 회원은 뺀다")
    void sentEventSkipsMutedAndHidden() {
        ConversationMember muted = ConversationMember.builder().id(13L).userId(4L).joinedAt(NOW.minusDays(3)).muted(true)
                .build();
        Conversation group = Conversation.builder().id(CONVERSATION).type(ConversationType.GROUP).title("그룹")
                .members(List.of(member(10, ME, null), member(11, PARTNER, null), member(12, 3, null), muted)).build();
        when(conversations.findByIdForUpdate(CONVERSATION)).thenReturn(Optional.of(group));
        when(relations.blockedUserIds(ME)).thenReturn(List.of(PARTNER));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verify(events).publishEvent(new MessageSentEvent(CONVERSATION, "그룹", "me", "안녕", null, List.of(3L)));
    }

    @Test
    @DisplayName("푸시(#383): 받을 사람이 없으면(상대가 알림을 끔) 이벤트를 발행하지 않고, 다시 보내기도 발행하지 않는다")
    void noSentEventWithoutRecipients() {
        ConversationMember muted = ConversationMember.builder().id(11L).userId(PARTNER).joinedAt(NOW.minusDays(3))
                .muted(true).build();
        direct(member(10, ME, null), muted);
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕"));

        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("다른 대화방에서 쓴 clientMessageId는 400 INVALID_INPUT")
    void clientIdReusedInOtherConversation() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.of(new StoredMessage(900, 77)));

        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(CommonErrorCode.INVALID_INPUT);
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("참여하지 않은 대화방에는 보낼 수 없다 (404), 저장 · 전달 없음")
    void notMember() {
        direct(member(10, 3, null), member(11, PARTNER, null));

        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "안녕")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.CONVERSATION_NOT_FOUND);
        verify(messages, never()).save(any());
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("사진: 대화방 잠금 → media 확인(채팅용 · 내 사진 · 확인 끝) → 이미 보낸 사진인지 → 사진과 함께 저장, 글이 비면 본문 없이")
    void sendImage() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "  ", 77L));

        var order = inOrder(conversations, media, messages);
        order.verify(conversations).findByIdForUpdate(CONVERSATION);
        order.verify(media).ensureAttachableToMessage(ME, 77L);
        order.verify(messages).existsByImageMediaId(77L);
        ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
        order.verify(messages).save(saved.capture());
        assertThat(saved.getValue().getAttachmentType()).isEqualTo(AttachmentType.IMAGE);
        assertThat(saved.getValue().getAttachmentMediaId()).isEqualTo(77L);
        assertThat(saved.getValue().getContent()).isNull();
    }

    @Test
    @DisplayName("장소: 공개 id → 내부 id로 바꿔 장소와 함께 저장 (글도 같이), 사진 확인은 하지 않음")
    void sendPlace() {
        UUID place = UUID.randomUUID();
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(queries.findShareablePlaceId(place)).thenReturn(Optional.of(300L));
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(SendMessageCommand.withPlace(ME, CONVERSATION, CLIENT_ID, "여기 어때?", place));

        ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
        verify(messages).save(saved.capture());
        assertThat(saved.getValue().getAttachmentType()).isEqualTo(AttachmentType.PLACE);
        assertThat(saved.getValue().getAttachmentPlaceId()).isEqualTo(300L);
        assertThat(saved.getValue().getAttachmentMediaId()).isNull();
        assertThat(saved.getValue().getContent()).isEqualTo("여기 어때?");
        verifyNoInteractions(media);
    }

    @Test
    @DisplayName("장소만 보내면 본문 없이 저장")
    void sendPlaceOnly() {
        UUID place = UUID.randomUUID();
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(queries.findShareablePlaceId(place)).thenReturn(Optional.of(300L));
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent(900)));

        service.send(SendMessageCommand.withPlace(ME, CONVERSATION, CLIENT_ID, " ", place));

        ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
        verify(messages).save(saved.capture());
        assertThat(saved.getValue().getContent()).isNull();
    }

    @Test
    @DisplayName("없거나 지워졌거나 공개가 아닌 장소는 404 PLACE_NOT_FOUND, 저장 · 전달 없음")
    void placeNotFound() {
        UUID place = UUID.randomUUID();
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(queries.findShareablePlaceId(place)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.send(SendMessageCommand.withPlace(ME, CONVERSATION, CLIENT_ID, "여기", place)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.PLACE_NOT_FOUND);
        verify(messages, never()).save(any());
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("게시물: 보내는 사람이 볼 수 있는지 feed in-port로 확인하고 게시물과 함께 저장, 받는 사람 중 볼 수 있는 사람을 정해 전달")
    void sendPost() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(feeds.findIdOf(POST_77.toString())).thenReturn(Optional.of(77L));
        when(feeds.isReadableBy(77L, ME)).thenReturn(true);
        when(messages.save(any())).thenReturn(900L);
        SentMessage sent = sentPost(900, 77);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));
        when(queries.findPostViewers(eq(77L), any())).thenReturn(new PostViewers(Set.of(ME), Set.of()));

        service.send(SendMessageCommand.withPost(ME, CONVERSATION, CLIENT_ID, "이거 봐", POST_77));

        ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
        verify(messages).save(saved.capture());
        assertThat(saved.getValue().getAttachmentType()).isEqualTo(AttachmentType.POST);
        assertThat(saved.getValue().getAttachmentFeedId()).isEqualTo(77L);
        assertThat(saved.getValue().getContent()).isEqualTo("이거 봐");
        verify(queries).findPostViewers(77L, Set.of(ME, PARTNER));
        ArgumentCaptor<SentMessage> pushed = ArgumentCaptor.forClass(SentMessage.class);
        verify(push).pushMessage(eq(List.of(ME, PARTNER)), pushed.capture());
        // 볼 수 없는 상대에게는 작성자만 있는 카드
        assertThat(pushed.getValue().messageFor(ME).post().preview()).isNotNull();
        assertThat(pushed.getValue().messageFor(PARTNER).post().preview()).isNull();
        assertThat(pushed.getValue().messageFor(PARTNER).post().author()).isNotNull();
        verifyNoInteractions(media);
    }

    @Test
    @DisplayName("게시물: 작성자와 차단 사이인 받는 사람에게는 작성자도 없는 카드, 차단 사이가 아닌 볼 수 없는 사람은 작성자만")
    void sendPostToBlocked() {
        long other = 12;
        when(conversations.findByIdForUpdate(CONVERSATION)).thenReturn(Optional.of(Conversation.builder()
                .id(CONVERSATION).type(ConversationType.GROUP)
                .members(List.of(member(10, ME, null), member(11, PARTNER, null), member(12, other, null))).build()));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(feeds.findIdOf(POST_77.toString())).thenReturn(Optional.of(77L));
        when(feeds.isReadableBy(77L, ME)).thenReturn(true);
        when(messages.save(any())).thenReturn(900L);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sentPost(900, 77)));
        when(queries.findPostViewers(eq(77L), any())).thenReturn(new PostViewers(Set.of(ME), Set.of(PARTNER)));

        service.send(SendMessageCommand.withPost(ME, CONVERSATION, CLIENT_ID, "", POST_77));

        ArgumentCaptor<SentMessage> pushed = ArgumentCaptor.forClass(SentMessage.class);
        verify(push).pushMessage(any(), pushed.capture());
        assertThat(pushed.getValue().messageFor(ME).post().author()).isNotNull();
        assertThat(pushed.getValue().messageFor(PARTNER).post().author()).isNull();
        assertThat(pushed.getValue().messageFor(PARTNER).post().preview()).isNull();
        assertThat(pushed.getValue().messageFor(other).post().author()).isNotNull();
        assertThat(pushed.getValue().messageFor(other).post().preview()).isNull();
    }

    @Test
    @DisplayName("보내는 사람이 볼 수 없는 게시물(없음 · 지움 · 숨김 · 공개 범위 밖)은 404 POST_NOT_FOUND, 저장 · 전달 없음")
    void postNotReadable() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(feeds.findIdOf(POST_77.toString())).thenReturn(Optional.of(77L));
        when(feeds.isReadableBy(77L, ME)).thenReturn(false);

        assertThatThrownBy(() -> service.send(SendMessageCommand.withPost(ME, CONVERSATION, CLIENT_ID, "", POST_77)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.POST_NOT_FOUND);
        verify(messages, never()).save(any());
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("게시물 메시지를 같은 clientMessageId로 다시 보내면 확인 없이, 보낸 사람이 지금 볼 수 있는지만 다시 정해 전송 확인")
    void duplicatePostIsResent() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.of(new StoredMessage(900, CONVERSATION)));
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sentPost(900, 77)));
        when(queries.findPostViewers(eq(77L), any())).thenReturn(PostViewers.NONE);

        service.send(SendMessageCommand.withPost(ME, CONVERSATION, CLIENT_ID, "", POST_77));

        verifyNoInteractions(feeds);
        verify(queries).findPostViewers(77L, Set.of(ME));
        ArgumentCaptor<SentMessage> resent = ArgumentCaptor.forClass(SentMessage.class);
        verify(push).resendToSender(resent.capture());
        assertThat(resent.getValue().messageFor(ME).post().preview()).isNull();
    }

    @Test
    @DisplayName("다른 메시지에 이미 보낸 사진은 409 MESSAGE_IMAGE_IN_USE, 저장 · 전달 없음")
    void imageAlreadyUsed() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        when(messages.existsByImageMediaId(77L)).thenReturn(true);

        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, "사진", 77L)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.MESSAGE_IMAGE_IN_USE);
        verify(messages, never()).save(any());
        verifyNoInteractions(push);
    }

    @Test
    @DisplayName("media가 거절한 사진(게시물용 · 남의 사진 등)은 그 오류 그대로, 저장 없음")
    void imageRejectedByMedia() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.empty());
        doThrow(new BusinessException(MediaErrorCode.MEDIA_PURPOSE_MISMATCH)).when(media).ensureAttachableToMessage(ME, 77L);

        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, null, 77L)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        verify(messages, never()).save(any());
    }

    @Test
    @DisplayName("사진 메시지를 같은 clientMessageId로 다시 보내면 사진 확인 없이 기존 메시지로 다시 확인 (이미 보낸 사진이라 409가 나면 안 됨)")
    void duplicateImageIsResentWithoutCheck() {
        direct(member(10, ME, null), member(11, PARTNER, null));
        when(messages.findBySenderAndClientMessageId(ME, CLIENT_ID)).thenReturn(Optional.of(new StoredMessage(900, CONVERSATION)));
        SentMessage sent = sent(900);
        when(queries.findSentMessage(900)).thenReturn(Optional.of(sent));

        service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, null, 77L));

        verify(push).resendToSender(sent);
        verifyNoInteractions(media);
        verify(messages, never()).existsByImageMediaId(anyLong());
    }

    @Test
    @DisplayName("본문 오류는 대화방을 잠그기 전에 거절")
    void invalidTextBeforeLock() {
        assertThatThrownBy(() -> service.send(new SendMessageCommand(ME, CONVERSATION, CLIENT_ID, " ")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ConversationErrorCode.EMPTY_MESSAGE);
        verifyNoInteractions(conversations, push);
    }

    @Test
    @DisplayName("읽음: 실제로 옮겼을 때만 참여 중인 회원에게 READ_UPDATED")
    void readPushesOnlyWhenAdvanced() {
        Conversation conversation = Conversation.builder().id(CONVERSATION).type(ConversationType.DIRECT)
                .members(List.of(member(10, ME, null), member(11, PARTNER, null))).build();
        when(conversations.findById(CONVERSATION)).thenReturn(Optional.of(conversation));
        when(messages.existsVisible(eq(CONVERSATION), anyLong(), any(), anyLong())).thenReturn(true);
        UUID myPublicId = UUID.randomUUID();
        when(queries.findUserPublicId(ME)).thenReturn(Optional.of(myPublicId));

        when(conversations.advanceLastRead(10, 900)).thenReturn(true);
        service.markRead(ME, CONVERSATION, 900L);
        verify(push).pushRead(List.of(ME, PARTNER), new ReadReceipt(CONVERSATION, myPublicId, 900));

        when(conversations.advanceLastRead(10, 901)).thenReturn(false); // 동시에 다른 요청이 더 뒤까지 옮김
        service.markRead(ME, CONVERSATION, 901L);
        verify(push, never()).pushRead(any(), eq(new ReadReceipt(CONVERSATION, myPublicId, 901)));
    }

    private void direct(ConversationMember... members) {
        Conversation conversation = Conversation.builder().id(CONVERSATION).type(ConversationType.DIRECT)
                .members(List.of(members)).build();
        when(conversations.findByIdForUpdate(CONVERSATION)).thenReturn(Optional.of(conversation));
    }

    private static ConversationMember member(long id, long userId, OffsetDateTime leftAt) {
        return ConversationMember.builder().id(id).userId(userId).joinedAt(NOW.minusDays(3)).leftAt(leftAt).build();
    }

    /** 보낸 사람 기준(볼 수 있음)의 게시물 메시지 */
    private static SentMessage sentPost(long id, long feedId) {
        SharedPost post = new SharedPost(feedId, "post-" + feedId, new ConversationPartner(UUID.randomUUID(), "author", null, null),
                new SharedPost.Preview(null, "게시물 본문"));
        MessageResult message = new MessageResult(id, CONVERSATION, new ConversationPartner(UUID.randomUUID(), "me", null, null),
                true, MessageType.TEXT, "이거 봐", null, NOW, AttachmentType.POST, null, post);
        return new SentMessage(message, ME, CLIENT_ID);
    }

    private static SentMessage sent(long id) {
        MessageResult message = new MessageResult(id, CONVERSATION, new ConversationPartner(UUID.randomUUID(), "me", null, null),
                true, MessageType.TEXT, "안녕", null, NOW);
        return new SentMessage(message, ME, CLIENT_ID);
    }

    @Test
    @DisplayName("메시지가 없을 때 '마지막까지 읽음'은 아무것도 하지 않는다")
    void readWithoutMessages() {
        when(conversations.findById(CONVERSATION)).thenReturn(Optional.of(Conversation.builder().id(CONVERSATION)
                .type(ConversationType.DIRECT).members(List.of(member(10, ME, null))).build()));
        when(messages.findLatestVisibleId(eq(CONVERSATION), any(), anyLong())).thenReturn(Optional.empty());

        service.markRead(ME, CONVERSATION, null);

        verify(conversations, never()).advanceLastRead(anyLong(), anyLong());
        verifyNoInteractions(push);
    }
}
