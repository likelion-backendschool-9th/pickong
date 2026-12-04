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
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 게시물 애그리거트 루트. 항목(사진 FeedPhoto · 텍스트 FeedNote)과 태그 장소(FeedPlace)를 함께 다룹니다.
 * 항목은 순서대로 나열되고, 장소는 항목마다 붙이는 속성이라 장소로 항목을 묶지 않습니다 (#308).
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
    /** 본문 나누기 (#308): 켜면 사진마다 한마디를 쓸 수 있고 게시물 본문은 선택 */
    private boolean splitContent;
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
    private List<FeedNote> notes = new ArrayList<>();
    @Builder.Default
    private List<FeedPlace> places = new ArrayList<>();
    /**
     * 작성자가 활동 중(ACTIVE)인지 (#103). 저장하지 않는 값이고 조회할 때 작성자 상태로 채움.
     * 탈퇴 유예 · 탈퇴 · 정지 · 영구 정지면 false → 남에게 숨김 (작성자 본인과 관리자는 봄)
     */
    @Builder.Default
    private boolean authorActive = true;

    /** 사진 · 텍스트 수 상한 (따로 셈, #308) */
    public static final int MAX_PHOTOS = 10;
    public static final int MAX_NOTES = 10;
    /** 한마디 · 텍스트 글자 수 상한 (코드 포인트) */
    public static final int MAX_ITEM_TEXT = 500;

    /**
     * @param splitContent 본문 나누기
     * @param items        사진 · 텍스트 (보여 줄 순서). 규칙은 {@link #replaceItems}
     */
    public static Feed create(Long userId, String content, Visibility visibility, boolean splitContent,
            List<FeedItemDraft> items) {
        Feed feed = Feed.builder()
                .publicId(UUID.randomUUID())
                .userId(userId)
                .build();
        feed.replaceItems(content, splitContent, items);
        feed.visibility = visibility;
        return feed;
    }

    /** 본문 · 항목을 통째로 바꿈. 확인에 실패하면 아무것도 바뀌지 않음 (공개 범위도 확인 뒤에 바꿈) */
    public void update(String content, Visibility visibility, boolean splitContent, List<FeedItemDraft> items) {
        replaceItems(content, splitContent, items);
        this.visibility = visibility;
    }

    /**
     * 이 게시물을 볼 수 있는지 판정함. 볼 수 없으면 모두 같은 404라서 게시물이 있는지 알 수 없음
     * 1. 삭제됨 → 404 → 2. 관리자는 통과 → 3. 숨김 글은 작성자만 → 4. 활동 중이 아닌 작성자(#103)의 글은 작성자만
     * → 5. 공개 범위(Visibility.allows)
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
        // 탈퇴 유예 · 탈퇴 · 정지 · 영구 정지 회원의 글은 남에게 없는 글처럼 404 (#103, 작성자 본인은 봄)
        if (!authorActive && viewer != ViewerRelation.OWNER) {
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

    /** 조회할 때 작성자가 활동 중이 아님을 표시 (#103, JpaFeedAdapter가 작성자 상태로 채움) */
    public void markAuthorInactive() {
        this.authorActive = false;
    }

    public List<FeedPhoto> getPhotos() {
        return List.copyOf(photos);
    }

    /**
     * 프로필 "게시물 N"(users.feed_count)에 세는 게시물인지 (#233)
     * 나만 보기(PRIVATE)는 세지 않음: 다른 사람에게 비공개 글이 몇 개인지 드러나지 않게 (인스타그램 보관함과 같은 방식)
     * 관리자가 숨긴 게시물도 세지 않음: 목록에서 안 보이는 글이 숫자에만 남지 않게
     */
    public boolean countsInProfile() {
        return visibility != Visibility.PRIVATE && hiddenAt == null;
    }

    public List<FeedPlace> getPlaces() {
        return List.copyOf(places);
    }

    public List<FeedNote> getNotes() {
        return List.copyOf(notes);
    }

    /**
     * 본문 · 항목을 확인하고 통째로 바꿈 (#308). 확인을 모두 통과한 뒤에만 값을 바꿈
     * 1. 개수: 사진 10장 · 텍스트 10개 (따로 셈)
     * → 2. 텍스트 글 필수, 한마디 · 텍스트는 500자까지
     * → 3. 본문: 나누기를 끄면 게시물 본문 필수(요청에서 먼저 400) · 한마디는 받지 않음,
     *          켜면 게시물 본문은 선택이지만 게시물 본문 · 한마디 · 텍스트 중 글이 하나는 있어야 함
     * → 4. 항목 순서대로 번호(sortOrder)를 매겨 사진 · 텍스트으로 나눔. 빈 한마디 · 빈 게시물 본문은 null
     * → 5. 게시물 장소(feed_places) = 항목 장소를 처음 나온 순서대로 중복 없이
     * 게시물 장소를 따로 두는 이유: 지도 · 장소 저장 · 장소 노출이 게시물 단위로 장소를 읽음 (텍스트 장소도 포함)
     */
    private void replaceItems(String content, boolean split, List<FeedItemDraft> items) {
        List<FeedItemDraft> list = items == null ? List.of() : items;
        long photoCount = list.stream().filter(i -> i.type() == FeedItemType.PHOTO).count();
        long noteCount = list.size() - photoCount;
        if (photoCount > MAX_PHOTOS) {
            throw new BusinessException(FeedErrorCode.FEED_PHOTO_LIMIT_EXCEEDED);
        }
        if (noteCount > MAX_NOTES) {
            throw new BusinessException(FeedErrorCode.FEED_NOTE_LIMIT_EXCEEDED);
        }
        for (FeedItemDraft item : list) {
            boolean blank = isBlank(item.text());
            if (item.type() == FeedItemType.NOTE && blank) {
                throw new BusinessException(FeedErrorCode.FEED_NOTE_CONTENT_REQUIRED);
            }
            if (item.type() == FeedItemType.PHOTO && !split && !blank) {
                throw new BusinessException(FeedErrorCode.FEED_PHOTO_CAPTION_NOT_ALLOWED);
            }
            if (!blank && item.text().codePointCount(0, item.text().length()) > MAX_ITEM_TEXT) {
                throw new BusinessException(FeedErrorCode.FEED_ITEM_TEXT_TOO_LONG);
            }
        }
        boolean anyText = !isBlank(content) || list.stream().anyMatch(i -> !isBlank(i.text()));
        if (!anyText) {
            throw new BusinessException(FeedErrorCode.FEED_TEXT_REQUIRED);
        }

        List<FeedPhoto> nextPhotos = new ArrayList<>();
        List<FeedNote> nextNotes = new ArrayList<>();
        for (int order = 0; order < list.size(); order++) {
            FeedItemDraft item = list.get(order);
            if (item.type() == FeedItemType.PHOTO) {
                nextPhotos.add(FeedPhoto.create(item.mediaFileId(), order, item.placeId(), blankToNull(item.text())));
            } else {
                nextNotes.add(FeedNote.create(order, item.placeId(), item.text()));
            }
        }
        this.content = blankToNull(content);
        this.splitContent = split;
        this.photos = nextPhotos;
        this.notes = nextNotes;
        this.places = new ArrayList<>(list.stream()
                .map(FeedItemDraft::placeId)
                .filter(Objects::nonNull)
                .distinct()
                .map(FeedPlace::create)
                .toList());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value;
    }
}
