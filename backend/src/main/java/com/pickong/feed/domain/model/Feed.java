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
    /** 본문 나누기 (#308). 켜면 카드마다 본문을 쓰고 content는 카드 본문을 이어 붙인 값 */
    private boolean splitContent;
    /** 장소 카드 (#308). 항상 1개 이상, 사진은 photos의 sectionOrder로 카드에 연결 */
    @Builder.Default
    private List<FeedSection> sections = new ArrayList<>();

    /** 카드 수 상한 (#308) */
    public static final int MAX_SECTIONS = 10;
    /** 게시물 전체 사진 수 상한 (#308) */
    public static final int MAX_PHOTOS = 10;
    /** 본문 나누기를 켰을 때 게시물 본문(content)에 카드 본문을 이어 붙이는 구분 (검색 · DM 카드 · 신고 스냅샷이 content를 읽음) */
    private static final String SECTION_JOINER = "\n\n";

    /**
     * 장소 카드로 게시물을 만듦 (#308). 규칙은 replaceSections
     *
     * @param content      본문 나누기를 껐을 때의 게시물 본문 (켰으면 무시하고 카드 본문을 이어 붙임)
     * @param splitContent 본문 나누기
     * @param sections     장소 카드 (1~10개, 사진은 합쳐 10장까지)
     */
    public static Feed create(Long userId, String content, Visibility visibility, boolean splitContent,
            List<FeedSectionDraft> sections) {
        Feed feed = Feed.builder()
                .publicId(UUID.randomUUID())
                .userId(userId)
                .visibility(visibility)
                .build();
        feed.replaceSections(content, splitContent, sections);
        return feed;
    }

    /** 본문 · 공개 범위 · 카드를 통째로 바꿈. 인자 규칙은 create와 같음 */
    public void update(String content, Visibility visibility, boolean splitContent, List<FeedSectionDraft> sections) {
        // 카드 규칙을 먼저 확인하고 바꿈: 규칙에 어긋나면 공개 범위도 그대로
        replaceSections(content, splitContent, sections);
        this.visibility = visibility;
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

    public List<FeedSection> getSections() {
        return List.copyOf(sections);
    }

    /**
     * 카드 · 사진 · 게시물 장소 · 본문을 통째로 바꿈 (#308)
     * 1. 카드 수(1~10) · 전체 사진 수(10장) 확인
     * → 2. 본문: 나누기를 켰으면 카드마다 본문 필수, 게시물 본문 = 카드 본문을 이어 붙인 값
     *          껐으면 게시물 본문 필수, 카드 본문은 받지 않음
     * → 3. 사진은 카드 순서대로 이어 번호를 매기고(sortOrder), 사진의 장소는 카드의 장소
     * → 4. 게시물 장소(feed_places) = 카드 장소를 처음 나온 순서대로 중복 없이 (사진 없는 카드의 장소도 포함)
     * 게시물 장소를 따로 두는 이유: 지도 · 장소 저장 등이 게시물 단위로 장소를 읽음
     */
    private void replaceSections(String content, boolean splitContent, List<FeedSectionDraft> drafts) {
        if (drafts == null || drafts.isEmpty() || drafts.size() > MAX_SECTIONS) {
            throw new BusinessException(FeedErrorCode.FEED_SECTION_COUNT_INVALID);
        }
        if (drafts.stream().mapToInt(d -> d.mediaFileIds().size()).sum() > MAX_PHOTOS) {
            throw new BusinessException(FeedErrorCode.FEED_PHOTO_LIMIT_EXCEEDED);
        }
        if (splitContent) {
            if (drafts.stream().anyMatch(d -> d.content() == null || d.content().isBlank())) {
                throw new BusinessException(FeedErrorCode.FEED_SECTION_CONTENT_REQUIRED);
            }
            this.content = String.join(SECTION_JOINER, drafts.stream().map(FeedSectionDraft::content).toList());
        } else {
            if (content == null || content.isBlank()) {
                throw new BusinessException(FeedErrorCode.FEED_CONTENT_REQUIRED);
            }
            if (drafts.stream().anyMatch(d -> d.content() != null)) {
                throw new BusinessException(FeedErrorCode.FEED_SECTION_CONTENT_NOT_ALLOWED);
            }
            this.content = content;
        }
        this.splitContent = splitContent;

        List<FeedSection> nextSections = new ArrayList<>();
        List<FeedPhoto> nextPhotos = new ArrayList<>();
        for (int order = 0; order < drafts.size(); order++) {
            FeedSectionDraft draft = drafts.get(order);
            nextSections.add(FeedSection.create(order, draft.placeId(), splitContent ? draft.content() : null));
            for (Long mediaFileId : draft.mediaFileIds()) {
                nextPhotos.add(FeedPhoto.create(mediaFileId, nextPhotos.size(), draft.placeId(), order));
            }
        }
        this.sections = nextSections;
        this.photos = nextPhotos;
        this.places = new ArrayList<>(nextSections.stream()
                .map(FeedSection::getPlaceId)
                .filter(Objects::nonNull)
                .distinct()
                .map(FeedPlace::create)
                .toList());
    }
}
