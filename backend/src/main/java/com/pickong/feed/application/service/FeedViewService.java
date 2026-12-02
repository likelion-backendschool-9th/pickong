package com.pickong.feed.application.service;

import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedPhotoRef;
import com.pickong.feed.application.dto.FeedView;
import com.pickong.feed.application.dto.FeedViewNote;
import com.pickong.feed.application.dto.FeedViewPhoto;
import com.pickong.feed.application.dto.FeedViewPlace;
import com.pickong.feed.application.port.in.FeedCoverUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import com.pickong.feed.application.port.out.FeedViewQueryPort;
import com.pickong.feed.domain.model.Feed;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedViewService implements FeedViewUseCase, FeedCoverUseCase {

    private final FeedViewQueryPort feedViewQueryPort;
    // 게시물 사진을 1시간 서명 주소로 바꿈 (feed → media, blueprint 6.2, #231)
    private final MediaDownloadUseCase mediaDownloadUseCase;

    public FeedViewService(FeedViewQueryPort feedViewQueryPort, MediaDownloadUseCase mediaDownloadUseCase) {
        this.feedViewQueryPort = feedViewQueryPort;
        this.mediaDownloadUseCase = mediaDownloadUseCase;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeedView> viewsOf(List<Feed> feeds, Long viewerId) {
        if (feeds.isEmpty()) {
            return List.of();
        }
        // 1. 게시물 id, 작성자 id 모으기 → 2. 종류별로 한 번씩 조회 → 3. 게시물마다 조립 (목록이어도 쿼리 수는 고정)
        List<Long> feedIds = feeds.stream().map(Feed::getId).toList();
        List<Long> authorIds = feeds.stream().map(Feed::getUserId).distinct().toList();
        Map<Long, FeedAuthor> authors = feedViewQueryPort.findAuthors(authorIds);
        // 작성자 본인이 보는 게시물 id: 사진 id(mediaFileId)를 응답에 넣어 수정할 때 남길 사진을 다시 보낼 수 있게 함 (#327)
        Set<Long> mine = viewerId == null ? Set.of() : feeds.stream()
                .filter(feed -> viewerId.equals(feed.getUserId())).map(Feed::getId).collect(Collectors.toSet());
        Map<Long, List<FeedViewPhoto>> photos = signPhotos(feedViewQueryPort.findPhotos(feedIds, viewerId), mine);
        Map<Long, List<FeedViewNote>> notes = feedViewQueryPort.findNotes(feedIds, viewerId);
        Map<Long, List<FeedViewPlace>> places = feedViewQueryPort.findPlaces(feedIds, viewerId);
        Map<Long, Long> commentCounts = feedViewQueryPort.findCommentCounts(feedIds);
        // 비로그인이면 좋아요 · 북마크 조회 없이 전부 false
        Set<Long> liked = viewerId == null ? Set.of() : feedViewQueryPort.findLikedFeedIds(viewerId, feedIds);
        Set<Long> bookmarked = viewerId == null ? Set.of() : feedViewQueryPort.findBookmarkedFeedIds(viewerId, feedIds);

        return feeds.stream()
                .map(feed -> new FeedView(
                        feed,
                        authors.getOrDefault(feed.getUserId(), FeedAuthor.unknown()),
                        photos.getOrDefault(feed.getId(), List.of()),
                        notes.getOrDefault(feed.getId(), List.of()),
                        places.getOrDefault(feed.getId(), List.of()),
                        commentCounts.getOrDefault(feed.getId(), 0L),
                        liked.contains(feed.getId()),
                        bookmarked.contains(feed.getId())))
                .toList();
    }

    /** 1. 확인이 끝난 사진을 순서대로 읽음(게시물 응답과 같은 쿼리) → 2. 첫 사진만 서명 */
    @Override
    @Transactional(readOnly = true)
    public Optional<String> coverPhotoUrl(Feed feed) {
        List<FeedPhotoRef> photos = feedViewQueryPort.findPhotos(List.of(feed.getId()), null)
                .getOrDefault(feed.getId(), List.of());
        if (photos.isEmpty()) {
            return Optional.empty();
        }
        String key = photos.getFirst().storageKey();
        return Optional.ofNullable(mediaDownloadUseCase.feedPhotoUrls(List.of(key)).get(key));
    }

    /**
     * 게시물별 사진(storage key) → 서명 주소 (순서 · 사진별 장소 그대로)
     * 1. 이 응답의 사진 key를 모아 media에 한 번에 서명 요청 (30분 단위로 맞춰 같은 30분 안에는 같은 주소, 1시간 유효)
     * → 2. 게시물별로 다시 나눔. 여기 오는 게시물은 부르는 쪽에서 공개 범위 검사를 이미 통과한 것뿐이라
     *    볼 수 없는 게시물의 사진 주소는 만들어지지 않음
     * → 3. 작성자 본인의 게시물(mine)만 사진 id를 남기고, 남의 게시물은 null (내부 숫자 id를 내보내지 않음, #327)
     */
    private Map<Long, List<FeedViewPhoto>> signPhotos(Map<Long, List<FeedPhotoRef>> refs, Set<Long> mine) {
        List<String> keys = refs.values().stream().flatMap(List::stream).map(FeedPhotoRef::storageKey).toList();
        Map<String, String> urls = mediaDownloadUseCase.feedPhotoUrls(keys);
        Map<Long, List<FeedViewPhoto>> photos = new LinkedHashMap<>();
        refs.forEach((feedId, list) -> photos.put(feedId, list.stream()
                .map(ref -> new FeedViewPhoto(urls.get(ref.storageKey()), ref.placePublicId(), ref.sortOrder(), ref.caption(),
                        mine.contains(feedId) ? ref.mediaFileId() : null))
                .toList()));
        return photos;
    }
}
