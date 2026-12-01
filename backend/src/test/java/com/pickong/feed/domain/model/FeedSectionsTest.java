package com.pickong.feed.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 게시물 장소 카드 규칙 (#308): 카드 수 · 사진 수 · 본문 나누기 · 사진과 게시물 장소 */
class FeedSectionsTest {

    private static FeedSectionDraft card(Long placeId, String content, Long... photos) {
        return new FeedSectionDraft(placeId, content, List.of(photos));
    }

    private static FeedErrorCode errorOf(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return (FeedErrorCode) e.getErrorCode();
        }
        throw new AssertionError("예외가 나지 않음");
    }

    @Test
    @DisplayName("본문 나누기 끔: 게시물 본문 그대로, 카드 본문은 null, 사진은 카드 순서대로 이어 번호가 붙고 카드의 장소를 가짐")
    void singleContent() {
        Feed feed = Feed.create(1L, "오늘의 여정", Visibility.PUBLIC, false,
                List.of(card(10L, null, 100L, 101L), card(null, null), card(20L, null, 102L)));

        assertThat(feed.getContent()).isEqualTo("오늘의 여정");
        assertThat(feed.isSplitContent()).isFalse();
        assertThat(feed.getSections()).extracting(FeedSection::getSortOrder, FeedSection::getPlaceId, FeedSection::getContent)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(0, 10L, null),
                        org.assertj.core.groups.Tuple.tuple(1, null, null),
                        org.assertj.core.groups.Tuple.tuple(2, 20L, null));
        assertThat(feed.getPhotos()).extracting(FeedPhoto::getMediaFileId, FeedPhoto::getSortOrder, FeedPhoto::getSectionOrder, FeedPhoto::getPlaceId)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(100L, 0, 0, 10L),
                        org.assertj.core.groups.Tuple.tuple(101L, 1, 0, 10L),
                        org.assertj.core.groups.Tuple.tuple(102L, 2, 2, 20L));
    }

    @Test
    @DisplayName("본문 나누기 켬: 카드마다 본문, 게시물 본문은 카드 본문을 빈 줄로 이어 붙인 값 (검색 · DM 카드가 content를 읽음)")
    void splitContent() {
        Feed feed = Feed.create(1L, null, Visibility.PUBLIC, true,
                List.of(card(10L, "라떼 맛집", 100L), card(20L, "웨이팅 2시간")));

        assertThat(feed.isSplitContent()).isTrue();
        assertThat(feed.getSections()).extracting(FeedSection::getContent).containsExactly("라떼 맛집", "웨이팅 2시간");
        assertThat(feed.getContent()).isEqualTo("라떼 맛집\n\n웨이팅 2시간");
    }

    @Test
    @DisplayName("게시물 장소: 사진 없는 카드의 장소도 포함, 같은 장소 두 번은 한 번만 (처음 나온 순서)")
    void placesFromAllCards() {
        Feed feed = Feed.create(1L, "글", Visibility.PUBLIC, false,
                List.of(card(10L, null, 100L), card(20L, null), card(10L, null, 101L), card(null, null)));

        assertThat(feed.getPlaces()).extracting(FeedPlace::getPlaceId).containsExactly(10L, 20L);
    }

    @Test
    @DisplayName("카드는 1~10개: 0개 · 11개면 400 FEED_SECTION_COUNT_INVALID")
    void sectionCount() {
        assertThat(errorOf(() -> Feed.create(1L, "글", Visibility.PUBLIC, false, List.of())))
                .isEqualTo(FeedErrorCode.FEED_SECTION_COUNT_INVALID);
        List<FeedSectionDraft> eleven = IntStream.range(0, 11).mapToObj(i -> card(null, null)).toList();
        assertThat(errorOf(() -> Feed.create(1L, "글", Visibility.PUBLIC, false, eleven)))
                .isEqualTo(FeedErrorCode.FEED_SECTION_COUNT_INVALID);
        List<FeedSectionDraft> ten = IntStream.range(0, 10).mapToObj(i -> card(null, null)).toList();
        assertThat(Feed.create(1L, "글", Visibility.PUBLIC, false, ten).getSections()).hasSize(10);
    }

    @Test
    @DisplayName("사진은 게시물 전체에서 10장까지: 카드에 나눠도 합쳐 11장이면 400 FEED_PHOTO_LIMIT_EXCEEDED")
    void photoLimit() {
        assertThat(errorOf(() -> Feed.create(1L, "글", Visibility.PUBLIC, false, List.of(
                card(null, null, 1L, 2L, 3L, 4L, 5L, 6L), card(null, null, 7L, 8L, 9L, 10L, 11L)))))
                .isEqualTo(FeedErrorCode.FEED_PHOTO_LIMIT_EXCEEDED);
        assertThat(Feed.create(1L, "글", Visibility.PUBLIC, false, List.of(
                card(null, null, 1L, 2L, 3L, 4L, 5L), card(null, null, 6L, 7L, 8L, 9L, 10L))).getPhotos()).hasSize(10);
    }

    @Test
    @DisplayName("본문 나누기 켬: 본문이 비었거나 공백뿐인 카드가 있으면 400 FEED_SECTION_CONTENT_REQUIRED")
    void splitRequiresEveryCardContent() {
        assertThat(errorOf(() -> Feed.create(1L, null, Visibility.PUBLIC, true, List.of(card(null, "글"), card(null, null)))))
                .isEqualTo(FeedErrorCode.FEED_SECTION_CONTENT_REQUIRED);
        assertThat(errorOf(() -> Feed.create(1L, null, Visibility.PUBLIC, true, List.of(card(null, "  ")))))
                .isEqualTo(FeedErrorCode.FEED_SECTION_CONTENT_REQUIRED);
    }

    @Test
    @DisplayName("본문 나누기 끔: 게시물 본문이 없으면 400 FEED_CONTENT_REQUIRED, 카드 본문을 보내면 400 FEED_SECTION_CONTENT_NOT_ALLOWED")
    void singleRules() {
        assertThat(errorOf(() -> Feed.create(1L, " ", Visibility.PUBLIC, false, List.of(card(null, null)))))
                .isEqualTo(FeedErrorCode.FEED_CONTENT_REQUIRED);
        assertThat(errorOf(() -> Feed.create(1L, "글", Visibility.PUBLIC, false, List.of(card(null, "카드 글")))))
                .isEqualTo(FeedErrorCode.FEED_SECTION_CONTENT_NOT_ALLOWED);
    }

    @Test
    @DisplayName("수정: 본문 나누기를 켜고 끄며 카드 · 사진 · 게시물 장소를 통째로 바꿈")
    void updateReplacesEverything() {
        Feed feed = Feed.create(1L, null, Visibility.PUBLIC, true, List.of(card(10L, "가", 100L), card(20L, "나")));

        feed.update("합친 글", Visibility.FOLLOWERS, false, List.of(card(30L, null, 101L)));

        assertThat(feed.isSplitContent()).isFalse();
        assertThat(feed.getContent()).isEqualTo("합친 글");
        assertThat(feed.getVisibility()).isEqualTo(Visibility.FOLLOWERS);
        assertThat(feed.getSections()).extracting(FeedSection::getPlaceId).containsExactly(30L);
        assertThat(feed.getPhotos()).extracting(FeedPhoto::getMediaFileId).containsExactly(101L);
        assertThat(feed.getPlaces()).extracting(FeedPlace::getPlaceId).containsExactly(30L);
    }

    @Test
    @DisplayName("규칙에 어긋나면 기존 값을 바꾸지 않음 (확인을 모두 마친 뒤 바꿈)")
    void invalidUpdateKeepsState() {
        Feed feed = Feed.create(1L, "원래 글", Visibility.PUBLIC, false, List.of(card(10L, null, 100L)));

        assertThatThrownBy(() -> feed.update(null, Visibility.PRIVATE, true, List.of(card(20L, null))))
                .isInstanceOf(BusinessException.class);

        assertThat(feed.getContent()).isEqualTo("원래 글");
        assertThat(feed.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(feed.isSplitContent()).isFalse();
        assertThat(feed.getSections()).extracting(FeedSection::getPlaceId).containsExactly(10L);
    }
}
