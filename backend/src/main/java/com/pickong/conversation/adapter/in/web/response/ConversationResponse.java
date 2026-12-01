package com.pickong.conversation.adapter.in.web.response;

import com.pickong.conversation.application.dto.ConversationPartner;
import com.pickong.conversation.application.dto.ConversationSummaryResult;
import com.pickong.conversation.application.dto.GroupMemberResult;
import com.pickong.conversation.application.dto.ReadPosition;
import com.pickong.conversation.domain.vo.ConversationType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 프론트 ConversationDto (1:1과 그룹).
 *
 * @param title       그룹 이름, 1:1은 null
 * @param imageUrl    그룹 대표 사진 주소 {@code /api/v1/conversations/{id}/image?v={사진 id}} (참여자만 열림, 사진이 바뀌면
 *                    주소도 바뀜). 사진이 없거나 1:1이면 null → 프론트가 참여자 얼굴을 보여 줌
 * @param partner     1:1 상대, 그룹은 null
 * @param members     그룹의 참여 중인 사람(나 포함, 들어온 순), 1:1은 빈 목록
 * @param memberCount 참여 중인 사람 수 (1:1은 2)
 * @param readPositions 참여 중인 사람(나 포함)의 읽음 위치. 메시지별 "안 읽은 사람 수"를 프론트가 계산합니다
 * @param muted       내 알림 끄기 (값만 저장)
 * @param blockedByMe 1:1 상대를 내가 차단했는지. true면 프론트가 입력창 대신 차단 해제 안내를 보여 줍니다 (#256).
 *                    그룹과, 상대가 나를 차단한 경우는 false (차단당한 사실은 알리지 않음)
 */
public record ConversationResponse(
        String id,
        ConversationType type,
        String title,
        String imageUrl,
        Partner partner,
        List<Member> members,
        int memberCount,
        MessageResponse lastMessage,
        long unreadCount,
        List<Read> readPositions,
        boolean muted,
        boolean blockedByMe,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /**
     * 프론트 UserSummaryDto. 화면은 아이디만 보여 주지만, nickname은 프론트 모양을 맞추려고 이름(없으면 아이디)을 넣습니다.
     */
    public record Partner(UUID id, String username, String nickname, String profileImageUrl) {

        static Partner from(ConversationPartner p) {
            return new Partner(p.publicId(), p.username(), p.name() != null ? p.name() : p.username(), p.profileImageUrl());
        }
    }

    /** 그룹 참여자 (UserSummaryDto + 나인지) */
    public record Member(UUID id, String username, String nickname, String profileImageUrl, boolean isMe) {

        static Member from(GroupMemberResult m) {
            return new Member(m.publicId(), m.username(), m.name() != null ? m.name() : m.username(), m.profileImageUrl(),
                    m.me());
        }
    }

    /** @param userId 회원 공개 id, @param lastReadMessageId 여기까지 읽음(문자열 id), 아직 없으면 null */
    public record Read(UUID userId, String lastReadMessageId) {

        static Read from(ReadPosition p) {
            return new Read(p.publicId(), p.lastReadMessageId() == null ? null : String.valueOf(p.lastReadMessageId()));
        }
    }

    public static ConversationResponse from(ConversationSummaryResult c) {
        return new ConversationResponse(String.valueOf(c.id()), c.type(), c.title(), imageUrl(c),
                c.partner() == null ? null : Partner.from(c.partner()),
                c.members().stream().map(Member::from).toList(), c.memberCount(),
                c.lastMessage() == null ? null : MessageResponse.from(c.lastMessage()), c.unreadCount(),
                c.readPositions().stream().map(Read::from).toList(), c.muted(), c.blockedByMe(),
                c.createdAt(), c.updatedAt());
    }

    /** 사진 id를 붙여 사진이 바뀌면 브라우저가 이전 사진을 캐시에서 쓰지 않게 합니다. */
    private static String imageUrl(ConversationSummaryResult c) {
        if (c.type() != ConversationType.GROUP || c.imageMediaId() == null) {
            return null;
        }
        return "/api/v1/conversations/" + c.id() + "/image?v=" + c.imageMediaId();
    }
}
