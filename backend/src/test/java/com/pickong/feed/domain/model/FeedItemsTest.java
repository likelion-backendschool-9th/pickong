package com.pickong.feed.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 게시물 항목(사진 · 포스트잇) 규칙 (#308): 개수 · 본문 나누기 · 순서 · 게시물 장소 */
class FeedItemsTest {

    private static final long CAFE = 1L;
    private static final long FOOD = 2L;

    private static Feed create(String content, boolean split, List<FeedItemDraft> items) {
        return Feed.create(7L, content, Visibility.PUBLIC, split, items);
    }

    @Test
    @DisplayName("사진 · 포스트잇이 보낸 순서대로 같은 순서 번호를 나눠 씀, 장소가 같아도 묶지 않음")
    void itemsKeepOrder() {
        Feed feed = create("본문", true, List.of(
                FeedItemDraft.photo(101L, CAFE, "라떼"),
                FeedItemDraft.note(FOOD, "웨이팅 2시간"),
                FeedItemDraft.photo(102L, CAFE, "디저트")));

        assertThat(feed.getPhotos()).extracting(FeedPhoto::getMediaFileId, FeedPhoto::getSortOrder, FeedPhoto::getPlaceId, FeedPhoto::getCaption)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(101L, 0, CAFE, "라떼"),
                        org.assertj.core.groups.Tuple.tuple(102L, 2, CAFE, "디저트"));
        assertThat(feed.getNotes()).extracting(FeedNote::getSortOrder, FeedNote::getPlaceId, FeedNote::getContent)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, FOOD, "웨이팅 2시간"));
        // 게시물 장소: 항목 장소를 처음 나온 순서대로 중복 없이 (포스트잇 장소 포함)
        assertThat(feed.getPlaces()).extracting(FeedPlace::getPlaceId).containsExactly(CAFE, FOOD);
        assertThat(feed.isSplitContent()).isTrue();
    }

    @Test
    @DisplayName("본문 나누기를 끄면 사진 본문을 받지 않음 (400), 빈 사진 본문은 괜찮음")
    void captionNeedsSplit() {
        assertError(() -> create("본문", false, List.of(FeedItemDraft.photo(101L, null, "사진 본문"))),
                FeedErrorCode.FEED_PHOTO_CAPTION_NOT_ALLOWED);

        Feed feed = create("본문", false, List.of(FeedItemDraft.photo(101L, null, "  ")));
        assertThat(feed.getPhotos().getFirst().getCaption()).isNull();
    }

    @Test
    @DisplayName("본문 나누기를 켜면 게시물 본문은 선택, 사진 본문만 써도 됨 (빈 본문은 null로 저장)")
    void splitMakesContentOptional() {
        Feed feed = create("  ", true, List.of(FeedItemDraft.photo(101L, null, "사진 본문"), FeedItemDraft.photo(102L, null, null)));

        assertThat(feed.getContent()).isNull();
        assertThat(feed.getPhotos()).extracting(FeedPhoto::getCaption).containsExactly("사진 본문", null);
    }

    @Test
    @DisplayName("글이 하나도 없으면 400 FEED_TEXT_REQUIRED (게시물 본문 · 사진 본문 · 포스트잇 중 하나는 있어야 함)")
    void someTextRequired() {
        assertError(() -> create(null, true, List.of(FeedItemDraft.photo(101L, null, " "))), FeedErrorCode.FEED_TEXT_REQUIRED);
        // 포스트잇만 있어도 글이 있는 것
        assertThat(create(null, true, List.of(FeedItemDraft.note(null, "메모"))).getNotes()).hasSize(1);
    }

    @Test
    @DisplayName("포스트잇 내용은 필수, 본문 나누기와 상관없이 씀")
    void noteNeedsContent() {
        assertError(() -> create("본문", false, List.of(FeedItemDraft.note(CAFE, " "))), FeedErrorCode.FEED_NOTE_CONTENT_REQUIRED);
        assertThat(create("본문", false, List.of(FeedItemDraft.note(CAFE, "메모"))).getNotes()).hasSize(1);
    }

    @Test
    @DisplayName("사진 10장 · 포스트잇 10개를 따로 셈: 사진 10장 + 포스트잇 10개는 되고, 하나라도 넘으면 400")
    void limitsAreSeparate() {
        List<FeedItemDraft> full = new ArrayList<>(photos(10));
        full.addAll(notes(10));
        assertThat(create("본문", false, full).getPhotos()).hasSize(10);

        assertError(() -> create("본문", false, photos(11)), FeedErrorCode.FEED_PHOTO_LIMIT_EXCEEDED);
        assertError(() -> create("본문", false, notes(11)), FeedErrorCode.FEED_NOTE_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("사진 본문 · 포스트잇은 500자까지 (코드 포인트 기준)")
    void textLength() {
        String ok = "가".repeat(Feed.MAX_ITEM_TEXT);
        assertThat(create("본문", false, List.of(FeedItemDraft.note(null, ok))).getNotes()).hasSize(1);
        assertError(() -> create("본문", false, List.of(FeedItemDraft.note(null, ok + "가"))), FeedErrorCode.FEED_ITEM_TEXT_TOO_LONG);
        assertError(() -> create("본문", true, List.of(FeedItemDraft.photo(101L, null, ok + "가"))), FeedErrorCode.FEED_ITEM_TEXT_TOO_LONG);
    }

    @Test
    @DisplayName("수정이 확인에 실패하면 본문 · 공개 범위 · 항목이 하나도 바뀌지 않음")
    void failedUpdateChangesNothing() {
        Feed feed = create("원래 본문", false, List.of(FeedItemDraft.photo(101L, CAFE, null)));

        assertError(() -> feed.update("새 본문", Visibility.PRIVATE, false, List.of(FeedItemDraft.photo(102L, null, "사진 본문"))),
                FeedErrorCode.FEED_PHOTO_CAPTION_NOT_ALLOWED);

        assertThat(feed.getContent()).isEqualTo("원래 본문");
        assertThat(feed.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(feed.getPhotos()).extracting(FeedPhoto::getMediaFileId).containsExactly(101L);
    }

    private static List<FeedItemDraft> photos(int count) {
        return LongStream.range(0, count).mapToObj(i -> FeedItemDraft.photo(100 + i, null, null)).toList();
    }

    private static List<FeedItemDraft> notes(int count) {
        return LongStream.range(0, count).mapToObj(i -> FeedItemDraft.note(null, "메모 " + i)).toList();
    }

    private static void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, FeedErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }
}
