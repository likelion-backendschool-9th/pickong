package com.pickong.feed.application.service;

import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedPhotoRef;
import com.pickong.feed.application.dto.FeedView;
import com.pickong.feed.application.dto.FeedViewPhoto;
import com.pickong.feed.application.dto.FeedViewPlace;
import com.pickong.feed.application.dto.FeedViewSection;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import com.pickong.feed.application.port.out.FeedViewQueryPort;
import com.pickong.feed.domain.model.Feed;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedViewService implements FeedViewUseCase {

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
        Map<Long, List<FeedViewPhoto>> photos = signPhotos(feedViewQueryPort.findPhotos(feedIds, viewerId));
        Map<Long, String> sectionPlaces = feedViewQueryPort.findSectionPlaces(feedIds, viewerId);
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
                        places.getOrDefault(feed.getId(), List.of()),
                        commentCounts.getOrDefault(feed.getId(), 0L),
                        liked.contains(feed.getId()),
                        bookmarked.contains(feed.getId()),
                        sectionsOf(feed, photos.getOrDefault(feed.getId(), List.of()), sectionPlaces)))
                .toList();
    }

    /**
     * 게시물의 장소 카드 (#308): 카드 순서 · 본문은 게시물에서, 사진은 사진이 속한 카드로 나눠서, 장소는 볼 수 있을 때만
     * 사진이 없는 카드도 그대로 둠 (화면이 본문을 포스트잇으로 그림)
     */
    private static List<FeedViewSection> sectionsOf(Feed feed, List<FeedViewPhoto> photos, Map<Long, String> sectionPlaces) {
        return feed.getSections().stream()
                .map(section -> new FeedViewSection(
                        sectionPlaces.get(section.getId()),
                        section.getContent(),
                        photos.stream().filter(photo -> section.getId().equals(photo.sectionId())).toList()))
                .toList();
    }

    /**
     * 게시물별 사진(storage key) → 서명 주소 (순서 · 사진별 장소 그대로)
     * 1. 이 응답의 사진 key를 모아 media에 한 번에 서명 요청 (30분 단위로 맞춰 같은 30분 안에는 같은 주소, 1시간 유효)
     * → 2. 게시물별로 다시 나눔. 여기 오는 게시물은 부르는 쪽에서 공개 범위 검사를 이미 통과한 것뿐이라
     *    볼 수 없는 게시물의 사진 주소는 만들어지지 않음
     */
    private Map<Long, List<FeedViewPhoto>> signPhotos(Map<Long, List<FeedPhotoRef>> refs) {
        List<String> keys = refs.values().stream().flatMap(List::stream).map(FeedPhotoRef::storageKey).toList();
        Map<String, String> urls = mediaDownloadUseCase.feedPhotoUrls(keys);
        Map<Long, List<FeedViewPhoto>> photos = new LinkedHashMap<>();
        refs.forEach((feedId, list) -> photos.put(feedId, list.stream()
                .map(ref -> new FeedViewPhoto(urls.get(ref.storageKey()), ref.placePublicId(), ref.sectionId()))
                .toList()));
        return photos;
    }
}
