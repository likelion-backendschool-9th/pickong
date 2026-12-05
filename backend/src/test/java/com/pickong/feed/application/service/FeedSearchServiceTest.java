package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.common.domain.Visibility;
import com.pickong.feed.application.port.in.FeedSearchUseCase;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.application.port.out.FeedSearchPort;
import com.pickong.feed.domain.model.Feed;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedSearchServiceTest {

    private static final long VIEWER = 1L;

    @Mock
    FeedSearchPort feedSearchPort;
    @Mock
    FeedRepository feedRepository;
    @Mock
    RelationQueryUseCase relationQueryUseCase;
    @Mock
    FeedAuthorStatusQueryPort authorStatus;

    @InjectMocks
    FeedSearchService service;

    @Test
    @DisplayName("빼는 작성자는 차단 사이 + 활동 중이 아닌 회원이고, 나는 내 상태와 관계없이 빼지 않는다")
    void excludedAuthors() {
        given(relationQueryUseCase.blockedUserIds(VIEWER)).willReturn(List.of(2L, 3L));
        given(authorStatus.hiddenAuthorIds()).willReturn(Set.of(3L, 4L, VIEWER));
        given(relationQueryUseCase.getFollowingIds(VIEWER)).willReturn(List.of());

        service.search(VIEWER, "성수");

        assertThat(excludedPassed()).containsExactlyInAnyOrder(2L, 3L, 4L);
    }

    @Test
    @DisplayName("팔로우한 작성자 중 차단 사이 · 활동 중이 아닌 회원은 팔로워 공개 대상에서 뺀다")
    void followeesWithoutExcluded() {
        given(relationQueryUseCase.blockedUserIds(VIEWER)).willReturn(List.of(2L));
        given(authorStatus.hiddenAuthorIds()).willReturn(Set.of(4L));
        given(relationQueryUseCase.getFollowingIds(VIEWER)).willReturn(List.of(2L, 4L, 5L, 6L));

        service.search(VIEWER, "성수");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> followees = ArgumentCaptor.forClass(Collection.class);
        verify(feedSearchPort).search(anyLong(), anyString(), anyCollection(), followees.capture(), anyInt());
        assertThat(followees.getValue()).containsExactly(5L, 6L);
    }

    @Test
    @DisplayName("앞뒤 공백을 뺀 검색어로 최대 50개를 찾고, 게시물은 찾은 순서(최신순)대로 돌려준다")
    void keepsSearchOrder() {
        given(relationQueryUseCase.blockedUserIds(VIEWER)).willReturn(List.of());
        given(authorStatus.hiddenAuthorIds()).willReturn(Set.of());
        given(relationQueryUseCase.getFollowingIds(VIEWER)).willReturn(List.of());
        given(feedSearchPort.search(VIEWER, "성수 카페", Set.of(), List.of(), FeedSearchUseCase.MAX_RESULTS))
                .willReturn(List.of(30L, 10L, 20L));
        // 저장소는 순서를 지키지 않음
        given(feedRepository.findAllByIds(List.of(30L, 10L, 20L))).willReturn(List.of(feed(10L), feed(20L), feed(30L)));

        List<Feed> found = service.search(VIEWER, "  성수 카페 ");

        assertThat(found).extracting(Feed::getId).containsExactly(30L, 10L, 20L);
    }

    @Test
    @DisplayName("검색과 읽기 사이에 없어진 게시물은 건너뛴다")
    void skipsMissing() {
        assertThat(FeedSearchService.inOrder(List.of(3L, 2L, 1L), List.of(feed(1L), feed(3L))))
                .extracting(Feed::getId).containsExactly(3L, 1L);
    }

    @Test
    @DisplayName("검색어가 없거나 공백뿐이면 아무것도 조회하지 않고 빈 목록")
    void emptyQuery() {
        for (String query : new String[] {null, "", "   "}) {
            assertThat(service.search(VIEWER, query)).isEmpty();
        }
        verifyNoInteractions(feedSearchPort, feedRepository, relationQueryUseCase, authorStatus);
    }

    private Collection<Long> excludedPassed() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> excluded = ArgumentCaptor.forClass(Collection.class);
        verify(feedSearchPort).search(anyLong(), anyString(), excluded.capture(), anyCollection(), anyInt());
        return excluded.getValue();
    }

    private static Feed feed(long id) {
        return Feed.builder().id(id).userId(9L).content("본문 " + id).visibility(Visibility.PUBLIC).build();
    }
}
