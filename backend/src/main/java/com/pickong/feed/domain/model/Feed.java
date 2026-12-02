package com.pickong.feed.domain.model;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 게시물 애그리거트 루트. 사진(FeedPhoto)과 태그 장소(FeedPlace)를 함께 다룹니다.
 * 댓글(Comment)과 좋아요 · 북마크는 별도 애그리거트입니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Feed {
    private Long id;
    private UUID publicId;
    private Long userId;
    private String content;
    private Visibility visibility;
    private long likeCount;
    private long commentCount;
    private long bookmarkCount;
    private boolean sponsored;
    private String sponsorName;
    private OffsetDateTime hiddenAt;
    private OffsetDateTime deletedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    @Builder.Default
    private List<FeedPhoto> photos = new ArrayList<>();
    @Builder.Default
    private List<FeedPlace> places = new ArrayList<>();

    /**
     * @param mediaFileIds  사진 (올린 순서)
     * @param photoPlaceIds 사진마다 붙인 장소의 내부 id. mediaFileIds와 같은 순서이고, 장소가 없는 사진은 null.
     *                      null이거나 짧으면 남은 사진은 장소 없음. 게시물 장소(places)는 이 값들에서 중복 없이 만듦 (#214)
     */
    public static Feed create(Long userId, String content, Visibility visibility,
            List<Long> mediaFileIds, List<Long> photoPlaceIds) {
        Feed feed = Feed.builder()
                .publicId(UUID.randomUUID())
                .userId(userId)
                .content(content)
                .visibility(visibility)
                .build();
        feed.replacePhotos(mediaFileIds, photoPlaceIds);
        return feed;
    }

    /** 사진 · 사진별 장소를 통째로 바꿈. 인자 규칙은 create와 같음 */
    public void update(String content, Visibility visibility, List<Long> mediaFileIds, List<Long> photoPlaceIds) {
        this.content = content;
        this.visibility = visibility;
        replacePhotos(mediaFileIds, photoPlaceIds);
    }

    /**
     * 이 게시물을 볼 수 있는지 판정함. 볼 수 없으면 모두 같은 404라서 게시물이 있는지 알 수 없음
     * 1. 삭제됨 → 404 → 2. 관리자는 통과 → 3. 숨김 글은 작성자만 → 4. 공개 범위(Visibility.allows)
     * relation이 null이면 가장 낮은 권한인 ANONYMOUS로 판정함
     */
    public void ensureReadable(ViewerRelation relation, boolean admin) {
        if (deletedAt != null) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
        if (admin) {
            return;
        }
        ViewerRelation viewer = relation == null ? ViewerRelation.ANONYMOUS : relation;
        if (hiddenAt != null && viewer != ViewerRelation.OWNER) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
        if (visibility == null || !visibility.allows(viewer)) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
    }

    /** 새 댓글, 좋아요, 북마크 추가: 볼 수 있어야 하고, 작성자도 숨김 글에는 추가할 수 없음 */
    public void ensureAcceptsInteraction(ViewerRelation relation) {
        ensureReadable(relation, false);
        if (hiddenAt != null) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
    }

    /** visibility와 반응 데이터는 건드리지 않습니다. 상태가 같으면 시각도 유지합니다. */
    public boolean changeHidden(boolean hidden, OffsetDateTime now) {
        if (deletedAt != null) throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        if ((hiddenAt != null) == hidden) return false;
        hiddenAt = hidden ? now : null;
        updatedAt = now;
        return true;
    }

    public static String normalizeModerationReason(String raw, boolean hiding) {
        String value = raw == null ? "" : raw;
        int start = 0;
        int end = value.length();
        while (start < end && reasonSpace(value.codePointAt(start))) start += Character.charCount(value.codePointAt(start));
        while (end > start && reasonSpace(value.codePointBefore(end))) end -= Character.charCount(value.codePointBefore(end));
        value = value.substring(start, end);
        if (value.isEmpty()) {
            if (hiding) throw new BusinessException(FeedErrorCode.FEED_HIDE_REASON_REQUIRED);
            return null;
        }
        if (value.codePointCount(0, value.length()) > 200) {
            throw new BusinessException(FeedErrorCode.FEED_MODERATION_REASON_TOO_LONG);
        }
        return value;
    }

    private static boolean reasonSpace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || codePoint == 0x85;
    }

    public List<FeedPhoto> getPhotos() {
        return List.copyOf(photos);
    }

    /**
     * 프로필 "게시물 N"(users.feed_count)에 세는 게시물인지 (#233)
     * 나만 보기(PRIVATE)는 세지 않음: 다른 사람에게 비공개 글이 몇 개인지 드러나지 않게 (인스타그램 보관함과 같은 방식)
     */
    public boolean countsInProfile() {
        return visibility != Visibility.PRIVATE;
    }

    public List<FeedPlace> getPlaces() {
        return List.copyOf(places);
    }

    // 1. 사진마다 같은 순서의 장소를 붙임 → 2. 게시물 장소 = 사진들의 장소를 처음 나온 순서대로 중복 없이
    // 게시물 장소(feed_places)를 따로 두는 이유: 지도 · 장소 저장 등이 게시물 단위로 장소를 읽음. 나중에 사진 없는 글의 장소도 여기에 둠 (#233)
    private void replacePhotos(List<Long> mediaFileIds, List<Long> photoPlaceIds) {
        List<Long> ids = mediaFileIds == null ? List.of() : mediaFileIds;
        List<Long> placeIds = photoPlaceIds == null ? List.of() : photoPlaceIds;
        this.photos = new ArrayList<>(IntStream.range(0, ids.size())
                .mapToObj(i -> FeedPhoto.create(ids.get(i), i, i < placeIds.size() ? placeIds.get(i) : null))
                .toList());
        this.places = new ArrayList<>(this.photos.stream()
                .map(FeedPhoto::getPlaceId)
                .filter(Objects::nonNull)
                .distinct()
                .map(FeedPlace::create)
                .toList());
    }
}
