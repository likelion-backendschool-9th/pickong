package com.pickong.feed.application.service;

import com.pickong.feed.application.port.in.FeedSearchUseCase;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.application.port.out.FeedSearchPort;
import com.pickong.feed.domain.model.Feed;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시물 검색 (#369). 보이는 조건의 재료(차단 · 팔로우 · 작성자 상태)는 피드 목록(FeedService)과 같은 방법으로 모읍니다:
 * follows · user_blocks는 social in-port로 받고(blueprint 6.1), 활동 중이 아닌 작성자는 작성자 상태 포트로 받습니다(#103).
 */
@Service
@Transactional(readOnly = true)
public class FeedSearchService implements FeedSearchUseCase {

    private final FeedSearchPort feedSearchPort;
    private final FeedRepository feedRepository;
    private final RelationQueryUseCase relationQueryUseCase;
    private final FeedAuthorStatusQueryPort authorStatus;

    public FeedSearchService(FeedSearchPort feedSearchPort, FeedRepository feedRepository,
            RelationQueryUseCase relationQueryUseCase, FeedAuthorStatusQueryPort authorStatus) {
        this.feedSearchPort = feedSearchPort;
        this.feedRepository = feedRepository;
        this.relationQueryUseCase = relationQueryUseCase;
        this.authorStatus = authorStatus;
    }

    /**
     * 1. 검색어 확인(비면 빈 목록) → 2. 빼는 작성자 = 차단 사이 + 활동 중이 아닌 회원(내 글은 내 상태와 관계없이 넣으므로 나는 뺌)
     * → 3. 팔로우한 작성자 중 빼는 작성자를 제외 → 4. 게시물 id를 최신순으로 찾음 → 5. 게시물을 읽어 찾은 순서대로 돌려줌
     */
    @Override
    public List<Feed> search(long viewerId, String query) {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return List.of();
        }
        Set<Long> excluded = new HashSet<>(relationQueryUseCase.blockedUserIds(viewerId));
        excluded.addAll(authorStatus.hiddenAuthorIds());
        excluded.remove(viewerId);
        List<Long> followees = relationQueryUseCase.getFollowingIds(viewerId).stream()
                .filter(id -> !excluded.contains(id))
                .toList();

        List<Long> ids = feedSearchPort.search(viewerId, q, Set.copyOf(excluded), followees, MAX_RESULTS);
        return inOrder(ids, feedRepository.findAllByIds(ids));
    }

    /** findAllByIds는 순서를 지키지 않으므로 검색 순서(최신순)대로 다시 놓습니다. 그사이 없어진 게시물은 건너뜁니다. */
    static List<Feed> inOrder(List<Long> ids, List<Feed> feeds) {
        Map<Long, Feed> byId = feeds.stream().collect(Collectors.toMap(Feed::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }
}
