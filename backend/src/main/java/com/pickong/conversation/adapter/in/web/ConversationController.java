package com.pickong.conversation.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.conversation.adapter.in.web.request.ChangeGroupImageRequest;
import com.pickong.conversation.adapter.in.web.request.CreateGroupRequest;
import com.pickong.conversation.adapter.in.web.request.InviteRequest;
import com.pickong.conversation.adapter.in.web.request.MarkReadRequest;
import com.pickong.conversation.adapter.in.web.request.OpenDirectRequest;
import com.pickong.conversation.adapter.in.web.request.UpdateConversationRequest;
import com.pickong.conversation.adapter.in.web.response.ConversationResponse;
import com.pickong.conversation.adapter.in.web.response.MessagePageResponse;
import com.pickong.conversation.adapter.in.web.response.UnreadCountResponse;
import com.pickong.conversation.application.dto.MessageImageLink;
import com.pickong.conversation.application.dto.MessagePageQuery;
import com.pickong.conversation.application.dto.OpenDirectResult;
import com.pickong.conversation.application.port.in.ConversationCommandUseCase;
import com.pickong.conversation.application.port.in.ConversationQueryUseCase;
import com.pickong.conversation.application.port.in.MessageUseCase;
import com.pickong.conversation.domain.vo.AttachmentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * DM 대화방 HTTP API. 모두 로그인이 필요합니다.
 * <p>
 * 메시지 보내기는 STOMP({@code /app/dm.send})로만 받으므로 HTTP 보내기 API는 없습니다 (blueprint 5.4, common 5.9).
 * 1:1과 그룹이 같은 자원입니다(type DIRECT | GROUP). 그룹은 방장 없이 멤버 누구나 이름 변경 · 초대, 내보내기는 없습니다.
 */
@RestController
@Validated
public class ConversationController {

    private final ConversationQueryUseCase queries;
    private final ConversationCommandUseCase commands;
    private final MessageUseCase messages;

    /** 캐시가 끝나기 전에 서명이 먼저 끝나지 않게 둔 여유 */
    private static final Duration IMAGE_CACHE_MARGIN = Duration.ofMinutes(1);

    public ConversationController(ConversationQueryUseCase queries, ConversationCommandUseCase commands,
                                  MessageUseCase messages) {
        this.queries = queries;
        this.commands = commands;
        this.messages = messages;
    }

    /** GET /api/v1/conversations — 내 대화 목록(1:1 · 그룹). 메시지가 있는 대화방만, 마지막 메시지가 최근인 순서 */
    @GetMapping("/conversations")
    public List<ConversationResponse> list(@CurrentUser LoginUser me) {
        return queries.myConversations(me.userId()).stream().map(ConversationResponse::from).toList();
    }

    /** GET /api/v1/conversations/unread-count — 안 읽은 메시지 수 (하단바 배지) */
    @GetMapping("/conversations/unread-count")
    public UnreadCountResponse unreadCount(@CurrentUser LoginUser me) {
        return new UnreadCountResponse(queries.unreadCount(me.userId()));
    }

    /**
     * POST /api/v1/conversations/direct — 1:1 대화방 열기. 새로 만들면 201, 이미 있으면 200.
     * 상대가 없거나 정상(ACTIVE) 회원이 아니면 404 USER_NOT_FOUND, 나 자신이면 400 SELF_CONVERSATION_NOT_ALLOWED
     */
    @PostMapping("/conversations/direct")
    public ResponseEntity<ConversationResponse> openDirect(@CurrentUser LoginUser me,
                                                           @Valid @RequestBody OpenDirectRequest request) {
        OpenDirectResult result = commands.openDirect(me.userId(), request.username());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ConversationResponse.from(result.conversation()));
    }

    /**
     * POST /api/v1/conversations/group — 그룹 만들기 (201). 나 포함 3~10명, 이름 1~20자, 대표 사진은 선택.
     * 400 INVALID_GROUP_TITLE · GROUP_TOO_SMALL, 409 GROUP_FULL, 404 USER_NOT_FOUND(없거나 ACTIVE가 아닌 아이디),
     * 사진 오류(404 MEDIA_NOT_FOUND, 400 MEDIA_NOT_UPLOADED · MEDIA_PURPOSE_MISMATCH, 409 MEDIA_UPLOAD_FAILED)
     */
    @PostMapping("/conversations/group")
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse createGroup(@CurrentUser LoginUser me, @Valid @RequestBody CreateGroupRequest request) {
        return ConversationResponse.from(
                commands.createGroup(me.userId(), request.title(), request.usernames(), request.imageMediaIdValue()));
    }

    /**
     * PATCH /api/v1/conversations/{conversationId} — 그룹 이름(멤버 누구나) · 내 알림 끄기. 보낸 항목만 바꿉니다.
     * 1:1에 이름을 보내면 400 NOT_A_GROUP
     */
    @PatchMapping("/conversations/{conversationId}")
    public ConversationResponse update(@CurrentUser LoginUser me, @PathVariable long conversationId,
                                       @RequestBody UpdateConversationRequest request) {
        return ConversationResponse.from(commands.update(me.userId(), conversationId, request.toCommand()));
    }

    /**
     * PUT /api/v1/conversations/{conversationId}/image — 그룹 대표 사진 바꾸기(멤버 누구나). 1:1이면 400 NOT_A_GROUP,
     * 사진 오류는 그룹 만들기와 같음
     */
    @PutMapping("/conversations/{conversationId}/image")
    public ConversationResponse changeImage(@CurrentUser LoginUser me, @PathVariable long conversationId,
                                            @Valid @RequestBody ChangeGroupImageRequest request) {
        return ConversationResponse.from(commands.changeImage(me.userId(), conversationId, request.mediaIdValue()));
    }

    /** DELETE /api/v1/conversations/{conversationId}/image — 그룹 대표 사진 빼기(멤버 누구나). 원래 없으면 그대로 200 */
    @DeleteMapping("/conversations/{conversationId}/image")
    public ConversationResponse removeImage(@CurrentUser LoginUser me, @PathVariable long conversationId) {
        return ConversationResponse.from(commands.changeImage(me.userId(), conversationId, null));
    }

    /**
     * GET /api/v1/conversations/{conversationId}/image — 그룹 대표 사진 열기. 참여 중이면 302로 서명된 저장소 주소로 보냅니다
     * (메시지 사진과 같은 캐시). 사진이 없으면 404 GROUP_IMAGE_NOT_FOUND
     */
    @GetMapping("/conversations/{conversationId}/image")
    public ResponseEntity<Void> groupImage(@CurrentUser LoginUser me, @PathVariable long conversationId) {
        return redirect(queries.groupImageUrl(me.userId(), conversationId));
    }

    /** POST /api/v1/conversations/{conversationId}/members — 그룹 초대(멤버 누구나). 이미 참여 중인 사람은 건너뜀. 409 GROUP_FULL */
    @PostMapping("/conversations/{conversationId}/members")
    public ConversationResponse invite(@CurrentUser LoginUser me, @PathVariable long conversationId,
                                       @Valid @RequestBody InviteRequest request) {
        return ConversationResponse.from(commands.invite(me.userId(), conversationId, request.usernames()));
    }

    /** GET /api/v1/conversations/{conversationId} — 없거나 참여 중이 아니면 404 CONVERSATION_NOT_FOUND */
    @GetMapping("/conversations/{conversationId}")
    public ConversationResponse detail(@CurrentUser LoginUser me, @PathVariable long conversationId) {
        return ConversationResponse.from(queries.getDetail(me.userId(), conversationId));
    }

    /**
     * GET /api/v1/conversations/{conversationId}/messages — 메시지 내역 (오래된 순). 읽음 위치는 바꾸지 않습니다.
     * {@code cursor}: 이 id보다 오래된 메시지, {@code after}: 이 id보다 새 메시지(끊김 복구). 둘 다 보내면 400 INVALID_INPUT.
     * {@code attachment=IMAGE|PLACE}: 그 첨부가 붙은 메시지만(공유한 사진 · 장소 모아 보기, cursor와만 함께 씀).
     * 장소는 지금 보여 줄 수 있는 장소만
     */
    @GetMapping("/conversations/{conversationId}/messages")
    public MessagePageResponse messages(
            @CurrentUser LoginUser me,
            @PathVariable long conversationId,
            @RequestParam(required = false) @Positive(message = "cursor를 확인해 주세요.") Long cursor,
            @RequestParam(required = false) @Positive(message = "after를 확인해 주세요.") Long after,
            @RequestParam(required = false) String attachment,
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "size는 1 이상이어야 합니다")
            @Max(value = 100, message = "size는 100 이하이어야 합니다") int size) {
        return MessagePageResponse.from(
                queries.messages(me.userId(), conversationId,
                        new MessagePageQuery(cursor, after, size, attachmentFilter(attachment))));
    }

    /** {@code attachment} 값: IMAGE · PLACE (공유한 사진 · 장소 모아 보기). 없으면 null, 그 밖의 값은 400 INVALID_INPUT */
    private static AttachmentType attachmentFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "IMAGE" -> AttachmentType.IMAGE;
            case "PLACE" -> AttachmentType.PLACE;
            default -> throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        };
    }

    /**
     * GET /api/v1/conversations/{conversationId}/messages/{messageId}/image — 메시지 사진 열기 (common 5.10).
     * 볼 수 있으면 302로 몇 분짜리 서명된 저장소 주소로 보냅니다. 사진 데이터는 서버를 거치지 않습니다.
     * 같은 브라우저가 서명이 끝나기 전까지만 다시 묻지 않게 서명 시간보다 1분 짧게 캐시합니다(private: 공유 캐시 금지).
     */
    @GetMapping("/conversations/{conversationId}/messages/{messageId}/image")
    public ResponseEntity<Void> image(@CurrentUser LoginUser me, @PathVariable long conversationId,
                                      @PathVariable long messageId) {
        return redirect(queries.imageUrl(me.userId(), conversationId, messageId));
    }

    private static ResponseEntity<Void> redirect(MessageImageLink link) {
        Duration cacheFor = link.validFor().minus(IMAGE_CACHE_MARGIN);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(link.url()))
                .cacheControl(CacheControl.maxAge(cacheFor.isNegative() ? Duration.ZERO : cacheFor).cachePrivate())
                .build();
    }

    /**
     * PATCH /api/v1/conversations/{conversationId}/read — 읽음 위치. 본문 {@code {"lastReadMessageId":"1001"}}은 선택이고,
     * 없으면 마지막 메시지까지. 뒤로 가지 않습니다. 이 대화방에서 볼 수 없는 메시지면 404 MESSAGE_NOT_FOUND
     */
    @PatchMapping("/conversations/{conversationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@CurrentUser LoginUser me, @PathVariable long conversationId,
                         @RequestBody(required = false) MarkReadRequest request) {
        messages.markRead(me.userId(), conversationId, request == null ? null : request.messageId());
    }

    /** DELETE /api/v1/conversations/{conversationId}/members/me — 나가기. 참여 중이 아니면 404 CONVERSATION_NOT_FOUND */
    @DeleteMapping("/conversations/{conversationId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@CurrentUser LoginUser me, @PathVariable long conversationId) {
        commands.leave(me.userId(), conversationId);
    }
}
