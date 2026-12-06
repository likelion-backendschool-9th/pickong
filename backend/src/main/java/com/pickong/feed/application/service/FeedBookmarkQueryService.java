package com.pickong.feed.application.service;

import com.pickong.feed.application.dto.BookmarkedFeedRef;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.port.in.FeedBookmarkQueryUseCase;
import com.pickong.feed.application.port.out.FeedBookmarkQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.model.Feed;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedBookmarkQueryService implements FeedBookmarkQueryUseCase {

    private final FeedBookmarkQueryPort bookmarks;
    private final FeedRepository feeds;

    public FeedBookmarkQueryService(FeedBookmarkQueryPort bookmarks, FeedRepository feeds) {
        this.bookmarks = bookmarks;
        this.feeds = feeds;
    }

    // 1. 볼 수 있는 북마크를 limit+1개 읽음 -> 2. 게시물을 한 번에 읽어 북마크 순서로 맞춤 -> 3. 마지막 북마크 위치가 다음 cursor
    @Override
    @Transactional(readOnly = true)
    public FeedPage getBookmarkedFeeds(long userId, FeedCursor cursor, int limit) {
        List<BookmarkedFeedRef> found = bookmarks.findReadableBookmarks(userId, cursor, limit + 1);
        boolean hasNext = found.size() > limit;
        List<BookmarkedFeedRef> page = hasNext ? found.subList(0, limit) : found;
        Map<Long, Feed> byId = feeds.findAllByIds(page.stream().map(BookmarkedFeedRef::feedId).toList()).stream()
                .collect(Collectors.toMap(Feed::getId, Function.identity()));
        List<Feed> ordered = page.stream().map(ref -> byId.get(ref.feedId())).filter(Objects::nonNull).toList();
        return new FeedPage(ordered, hasNext ? page.get(page.size() - 1).position() : null, hasNext);
    }
}
