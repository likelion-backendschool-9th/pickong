package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.feed.application.dto.FeedEvidence;
import com.pickong.feed.application.dto.FeedEvidence.Item;
import com.pickong.feed.application.dto.FeedEvidence.Kind;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedNote;
import com.pickong.feed.domain.model.FeedPhoto;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 신고용 게시물 모습 (#362): 경우의 수와 전체 글 모양 */
@ExtendWith(MockitoExtension.class)
class FeedEvidenceQueryServiceTest {

    @Mock
    private FeedRepository feedRepository;

    @InjectMocks
    private FeedEvidenceQueryService service;

    @Test
    @DisplayName("사진과 텍스트를 sort_order대로 합쳐 1부터 번호를 매기고, 사진 id는 항목 순서대로")
    void mergesItemsInOrder() {
        given(feedRepository.findById(1L)).willReturn(feed("본문",
                List.of(photo(0, 101L, "라떼"), photo(2, 102L, null)),
                List.of(note(1, "웨이팅 2시간"))));

        FeedEvidence evidence = service.evidenceOf(1L).orElseThrow();

        assertThat(evidence.items()).containsExactly(
                new Item(Kind.PHOTO, 1, "라떼", 101L),
                new Item(Kind.NOTE, 2, "웨이팅 2시간", null),
                new Item(Kind.PHOTO, 3, null, 102L));
        assertThat(evidence.mediaFileIds()).containsExactly(101L, 102L);
        assertThat(evidence.fullText()).isEqualTo("""
                본문

                [사진 1] 라떼
                [텍스트 2] 웨이팅 2시간
                [사진 3]""");
    }

    @Test
    @DisplayName("본문 없이 한마디, 텍스트만 쓴 글(#308)도 글이 빠지지 않음")
    void itemsWithoutContent() {
        given(feedRepository.findById(1L)).willReturn(feed(null, List.of(photo(0, 101L, "욕설 한마디")), List.of()));

        assertThat(service.evidenceOf(1L).orElseThrow().fullText()).isEqualTo("[사진 1] 욕설 한마디");
    }

    @Test
    @DisplayName("본문만 있으면 본문 그대로, 사진만 있고 글이 없으면 사진 표시만, 아무것도 없으면 빈 문자열")
    void textShapes() {
        given(feedRepository.findById(1L)).willReturn(feed("본문만", List.of(), List.of()));
        given(feedRepository.findById(2L)).willReturn(feed("  ", List.of(photo(0, 101L, " ")), List.of()));
        given(feedRepository.findById(3L)).willReturn(feed(null, List.of(), List.of()));

        assertThat(service.evidenceOf(1L).orElseThrow().fullText()).isEqualTo("본문만");
        assertThat(service.evidenceOf(2L).orElseThrow().fullText()).isEqualTo("[사진 1]");
        assertThat(service.evidenceOf(3L).orElseThrow().fullText()).isEmpty();
    }

    @Test
    @DisplayName("없는 게시물, 삭제된 게시물은 빈 값. 숨김 게시물은 그대로 돌려줌")
    void missingDeletedHidden() {
        given(feedRepository.findById(9L)).willThrow(new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        given(feedRepository.findById(1L)).willReturn(Feed.builder().id(1L).userId(3L).content("지움")
                .deletedAt(OffsetDateTime.now()).build());
        given(feedRepository.findById(2L)).willReturn(Feed.builder().id(2L).userId(3L).content("숨김")
                .hiddenAt(OffsetDateTime.now()).build());

        assertThat(service.evidenceOf(9L)).isEmpty();
        assertThat(service.evidenceOf(1L)).isEmpty();
        assertThat(service.evidenceOf(2L)).hasValueSatisfying(e -> assertThat(e.fullText()).isEqualTo("숨김"));
    }

    @Test
    @DisplayName("FEED_NOT_FOUND가 아닌 업무 오류는 빈 값으로 가리지 않고 그대로 던짐")
    void otherErrorsPropagate() {
        given(feedRepository.findById(1L)).willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT));

        assertThatThrownBy(() -> service.evidenceOf(1L)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CommonErrorCode.INVALID_INPUT);
    }

    @Test
    @DisplayName("여러 게시물을 한 번에: 없는 id와 삭제된 게시물은 빠지고, 숨김 게시물은 그대로. 빈 목록은 조회하지 않음")
    void batch() {
        Feed live = Feed.builder().id(1L).userId(3L).content("본문")
                .photos(List.of(photo(0, 101L, "라떼"))).notes(List.of()).build();
        Feed hidden = Feed.builder().id(2L).userId(3L).content("숨김").hiddenAt(OffsetDateTime.now()).build();
        Feed deleted = Feed.builder().id(3L).userId(3L).content("지움").deletedAt(OffsetDateTime.now()).build();
        given(feedRepository.findAllByIds(List.of(1L, 2L, 3L, 9L))).willReturn(List.of(live, hidden, deleted));

        var found = service.evidenceOf(List.of(1L, 2L, 3L, 9L));

        assertThat(found).containsOnlyKeys(1L, 2L);
        assertThat(found.get(1L).fullText()).isEqualTo("본문\n\n[사진 1] 라떼");
        assertThat(found.get(2L).fullText()).isEqualTo("숨김");
    }

    @Test
    @DisplayName("여러 게시물 조회에 빈 목록을 주면 DB를 읽지 않고 빈 맵")
    void batchEmpty() {
        assertThat(service.evidenceOf(List.<Long>of())).isEmpty();
        verifyNoInteractions(feedRepository);
    }

    private static Feed feed(String content, List<FeedPhoto> photos, List<FeedNote> notes) {
        return Feed.builder().id(1L).userId(3L).content(content).photos(photos).notes(notes).build();
    }

    private static FeedPhoto photo(int sortOrder, long mediaFileId, String caption) {
        return FeedPhoto.builder().sortOrder(sortOrder).mediaFileId(mediaFileId).caption(caption).build();
    }

    private static FeedNote note(int sortOrder, String content) {
        return FeedNote.builder().sortOrder(sortOrder).content(content).build();
    }
}
