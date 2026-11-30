package com.pickong.conversation.adapter.in.web.response;

import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.SharedPlace;
import com.pickong.conversation.application.dto.SharedPost;
import com.pickong.conversation.domain.vo.AttachmentType;

/**
 * 프론트 MessageAttachmentDto (common 5.9). 메시지 목록 API와 실시간 MESSAGE_CREATED가 같은 형식을 씁니다.
 * <p><b>STOMP 이벤트와 공유함:</b> out-adapter인 {@code adapter/out/websocket/payload/DmEventPayload}도 이 클래스를 씁니다.
 * 프론트는 내역과 실시간 첨부를 같은 타입(MessageAttachmentDto)으로 읽으므로 두 형식이 갈라지면 안 됩니다.
 * 그래서 이 클래스를 바꾸면 실시간 이벤트도 함께 바뀌는 것이 의도입니다.
 * <ul>
 *   <li>사진 {@code {type: "IMAGE", url}}: 바뀌지 않는 우리 API 주소, 열면 서명된 저장소 주소로 302 (common 5.10)</li>
 *   <li>장소 {@code {type: "PLACE", place: PlaceDto | null}}: 지워졌거나 공개가 아닌 장소는 null ('찾을 수 없는 장소')</li>
 *   <li>게시물 {@code {type: "POST", author: UserSummaryDto | null, post: {id, imageUrl, excerpt} | null}}: 보는 사람이
 *       볼 수 없으면 post null('볼 수 없는 게시물'), 작성자는 그래도 보여 줌. 작성자와 차단 사이거나 게시물이 실제로
 *       지워졌으면 둘 다 null. excerpt는 본문의 첫 줄 100자까지</li>
 * </ul>
 */
public sealed interface MessageAttachmentResponse {

    /** @return 첨부가 없으면 null */
    static MessageAttachmentResponse from(MessageResult m) {
        if (m.attachment() == AttachmentType.IMAGE) {
            return new Image(m.attachment().name(), m.imagePath());
        }
        if (m.attachment() == AttachmentType.PLACE) {
            return new Place(m.attachment().name(), m.place() == null ? null : PlaceCard.from(m.place()));
        }
        if (m.attachment() == AttachmentType.POST) {
            SharedPost shared = m.post();
            return new Post(m.attachment().name(),
                    shared == null || shared.author() == null ? null : MessageResponse.Sender.from(shared.author()),
                    shared == null || shared.preview() == null ? null : PostCard.from(shared));
        }
        return null;
    }

    record Image(String type, String url) implements MessageAttachmentResponse {
    }

    record Place(String type, PlaceCard place) implements MessageAttachmentResponse {
    }

    record Post(String type, MessageResponse.Sender author, PostCard post) implements MessageAttachmentResponse {
    }

    /** 게시물 카드: 게시물 id(게시물 API의 id) · 첫 사진(없으면 null) · 본문 */
    record PostCard(String id, String imageUrl, String excerpt) {

        static PostCard from(SharedPost p) {
            return new PostCard(String.valueOf(p.feedId()), p.preview().imageUrl(), p.preview().excerpt());
        }
    }

    /** 프론트 PlaceDto. 장소 상세에만 있는 영업시간은 null (게시물의 장소 응답과 같은 기준) */
    record PlaceCard(String id, String name, String address, String region, double lat, double lng, String category,
                     boolean isCustom, String visibility, String description, String imageUrl, Object businessHours) {

        static PlaceCard from(SharedPlace p) {
            // 사용자가 지도에서 직접 등록한 장소(CUSTOM)만 isCustom
            return new PlaceCard(p.publicId().toString(), p.name(), p.address(), p.region(), p.lat(), p.lng(),
                    p.category(), "CUSTOM".equals(p.sourceType()), p.visibility(), p.description(), p.imageUrl(), null);
        }
    }
}
