package com.pickong.feed.adapter.in.web.response;

import com.pickong.common.domain.Visibility;
import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedView;
import com.pickong.feed.application.dto.FeedViewNote;
import com.pickong.feed.application.dto.FeedViewPhoto;
import com.pickong.feed.domain.model.FeedItemType;
import com.pickong.feed.application.dto.FeedViewPlace;
import com.pickong.feed.domain.model.Feed;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 게시물 응답. 프론트 {@code entities/post/api/dto.ts}의 PostDto 모양
 * 내부 순번 작성자 id(userId)는 내보내지 않고 author.id(users.public_id)만 내보냄
 *
 * @param id     게시물 id. 경로가 아직 숫자 id를 받아서 숫자 id의 문자열 (public_id로 바꾸는 작업은 #200)
 * @param photos       사진만 순서대로 + 사진별 장소(#214) · 한마디(#308). 텍스트를 모르는 화면도 계속 쓸 수 있게 둠
 * @param items        사진 · 텍스트를 보여 줄 순서대로 (#308). 새 화면은 이것으로 그림
 * @param content      게시물 전체 본문. 본문 나누기를 켜고 비워 두면 null
 * @param splitContent 본문 나누기 (#308)
 */
public record FeedResponse(
        String id,
        Author author,
        List<Photo> photos,
        List<Item> items,
        List<Place> places,
        String content,
        boolean splitContent,
        Visibility visibility,
        long likeCount,
        long commentCount,
        boolean isLiked,
        boolean isBookmarked,
        boolean sponsored,
        String sponsorName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** 작성자 요약. 프론트 화면은 아이디 · 프로필 사진 · 지역만 씀 */
    public record Author(String id, String username, String nickname, String profileImageUrl, String region) {
        static Author from(FeedAuthor author) {
            return new Author(author.publicId(), author.username(), author.nickname(), author.profileImageUrl(), author.region());
        }
    }

    /** 사진 한 장 */
    /** mediaFileId: 작성자 본인이 볼 때만 값 (수정할 때 남길 사진을 다시 보냄, #327), 아니면 null */
    public record Photo(String url, String placeId, String caption, Long mediaFileId) {
    }

    /**
     * 게시물 항목 하나 (#308)
     * <pre>
     * 사진     { "type": "PHOTO", "url": "...", "placeId": "...", "caption": "한마디 또는 null", "mediaFileId": 101(본인만) }
     * 텍스트 { "type": "NOTE",  "placeId": "...", "text": "텍스트 내용" }
     * </pre>
     */
    public record Item(String type, String url, String placeId, String caption, String text, Long mediaFileId) {
        static Item photo(FeedViewPhoto photo) {
            return new Item(FeedItemType.PHOTO.name(), photo.url(), photo.placePublicId(), photo.caption(), null, photo.mediaFileId());
        }

        static Item note(FeedViewNote note) {
            return new Item(FeedItemType.NOTE.name(), null, note.placePublicId(), null, note.content(), null);
        }
    }

    /** 게시물에 연결된 장소. 프론트 PlaceDto에서 장소 상세에만 있는 값(영업시간, 대표 사진)은 null */
    public record Place(
            String id,
            String name,
            String address,
            String region,
            double lat,
            double lng,
            String category,
            boolean isCustom,
            String visibility,
            String description,
            String imageUrl,
            Object businessHours) {
        static Place from(FeedViewPlace place) {
            // 사용자가 지도에서 직접 등록한 장소(CUSTOM)만 isCustom
            return new Place(place.publicId(), place.name(), place.address(), place.region(), place.lat(), place.lng(),
                    place.category(), "CUSTOM".equals(place.sourceType()), place.visibility(), place.description(), null, null);
        }
    }

    public static FeedResponse from(FeedView view) {
        Feed feed = view.feed();
        List<Place> places = view.places().stream().map(Place::from).toList();
        // 사진마다 붙인 장소 (#214). 장소가 여러 개여도 어느 사진의 장소인지 그대로 나감
        List<Photo> photos = view.photos().stream()
                .map(photo -> new Photo(photo.url(), photo.placePublicId(), photo.caption(), photo.mediaFileId())).toList();
        // 사진 · 텍스트는 같은 순서 번호를 쓰므로 번호순으로 합치면 항목 순서 (#308)
        List<Item> items = java.util.stream.Stream.concat(
                        view.photos().stream().map(p -> java.util.Map.entry(p.sortOrder(), Item.photo(p))),
                        view.notes().stream().map(n -> java.util.Map.entry(n.sortOrder(), Item.note(n))))
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(java.util.Map.Entry::getValue)
                .toList();
        return new FeedResponse(
                // 게시물 공개 id (UUID). 내부 숫자 id는 밖에 내지 않음 (#200)
                feed.getPublicId().toString(),
                Author.from(view.author()),
                photos,
                items,
                places,
                feed.getContent(),
                feed.isSplitContent(),
                feed.getVisibility(),
                feed.getLikeCount(),
                view.commentCount(),
                view.liked(),
                view.bookmarked(),
                feed.isSponsored(),
                feed.getSponsorName(),
                feed.getCreatedAt(),
                feed.getUpdatedAt());
    }
}
