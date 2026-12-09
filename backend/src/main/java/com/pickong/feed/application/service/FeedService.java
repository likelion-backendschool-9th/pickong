package com.pickong.feed.application.service;

import java.util.function.Function;
import com.pickong.feed.domain.model.RegionFilter;
import com.pickong.feed.application.port.out.FeedRecommendationQueryPort;
import com.pickong.feed.application.port.out.FeedRegionQueryPort;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.dto.FeedItemInput;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.RecommendedCursor;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.dto.FeedPlaceGroup;
import com.pickong.feed.application.dto.FeedPlaceSummary;
import com.pickong.feed.application.dto.UpdateFeedCommand;
import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedPlaceQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedItemDraft;
import com.pickong.feed.domain.model.FeedPhoto;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.port.in.UserCounterUseCase;
import com.pickong.user.application.port.in.UserInterestUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import com.pickong.common.domain.BoundingBox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedService implements FeedUseCase {
    private final FeedRepository feedRepository;
    private final FeedPlaceQueryPort feedPlaceQueryPort;
    private final UserQueryUseCase userQueryUseCase;
    private final RelationQueryUseCase relationQueryUseCase;
    // 게시물에 연결할 사진이 본인 것이고 업로드 확인이 끝났는지 확인함 (feed → media, blueprint 6.2)
    private final MediaAttachmentUseCase mediaAttachmentUseCase;
    // 프로필 게시물 수(users.feed_count)는 user 모듈 숫자라 작성 · 삭제 때 +1 · -1을 요청함 (feed → user, blueprint 6.2)
    private final UserCounterUseCase userCounterUseCase;
    // 사진에 붙일 장소가 연결해도 되는 장소인지 확인하고 공개 id → 내부 id로 바꿈 (feed → place, blueprint 6.2)
    private final PlaceLinkUseCase placeLinkUseCase;
    // 활동 중이 아닌 작성자(탈퇴 유예 · 탈퇴 · 정지 · 영구 정지)의 글을 목록에서 뺌 (#103)
    private final FeedAuthorStatusQueryPort authorStatus;
    private final FeedRegionQueryPort feedRegionQueryPort;
    private final FeedRecommendationQueryPort recommendationQueryPort;
    private final UserInterestUseCase userInterestUseCase;

    public FeedService(FeedRepository feedRepository,
                       FeedPlaceQueryPort feedPlaceQueryPort,
                       UserQueryUseCase userQueryUseCase,
                       RelationQueryUseCase relationQueryUseCase,
                       MediaAttachmentUseCase mediaAttachmentUseCase,
                       UserCounterUseCase userCounterUseCase,
                       PlaceLinkUseCase placeLinkUseCase,
                       FeedAuthorStatusQueryPort authorStatus,
                       FeedRegionQueryPort feedRegionQueryPort,
                       FeedRecommendationQueryPort recommendationQueryPort,
                       UserInterestUseCase userInterestUseCase) {
        this.recommendationQueryPort = recommendationQueryPort;
        this.userInterestUseCase = userInterestUseCase;
        this.feedRegionQueryPort = feedRegionQueryPort;
        this.authorStatus = authorStatus;
        this.feedRepository = feedRepository;
        this.feedPlaceQueryPort = feedPlaceQueryPort;
        this.userQueryUseCase = userQueryUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
        this.mediaAttachmentUseCase = mediaAttachmentUseCase;
        this.userCounterUseCase = userCounterUseCase;
        this.placeLinkUseCase = placeLinkUseCase;
    }

    @Override
    @Transactional(readOnly = true)
    public Feed getFeed(Long feedId) {
        return getFeed(feedId, null, false);
    }

    @Override
    @Transactional(readOnly = true)
    public Feed getFeed(Long feedId, Long viewerId, boolean admin) {
        Feed feed = feedRepository.findById(feedId);
        // 관리자면 관계를 계산하지 않고 통과, 아니면 보는 사람과 작성자의 관계로 공개 범위 판정
        feed.ensureReadable(admin ? null : relationQueryUseCase.relationOf(viewerId, feed.getUserId()), admin);
        return feed;
    }

    @Override
    @Transactional(readOnly = true)
    public FeedPage getRecommendedFeeds(Long userId, FeedCursor cursor, int limit) {
        // 추천 탭은 처음 보는 사람의 글을 발견하는 곳이라 다른 사람의 PUBLIC만 (팔로워 공개 글은 팔로잉 탭에서만 보임)
        // 차단 사이인 회원(양방향)의 글은 뺌. 요청마다 새로 받아서 차단 · 해제가 바로 반영됨
        // limit+1개 조회해서 hasNext 판별
        List<Feed> feeds = feedRepository.findRecommendedFeeds(userId, excludedFromRecommended(userId), cursor, limit + 1);
        return toPage(feeds, limit);
    }

    // 추천에서 뺄 회원: 차단 사이 + 활동 중이 아닌 작성자 (#103). SQL에 넘겨 페이지 크기가 어긋나지 않게 함
    private List<Long> excludedFromRecommended(Long userId) {
        Set<Long> excluded = new HashSet<>(relationQueryUseCase.blockedUserIds(userId));
        excluded.addAll(authorStatus.hiddenAuthorIds());
        return List.copyOf(excluded);
    }

    /**
     * 추천 탭 (#602): 취향 줄기와 탐색 줄기를 3 : 2로 섞어 한 페이지를 채움
     * 1. 내 장소 취향의 카테고리 → 2. 두 줄기에서 id를 최신순으로 limit+1개씩 → 3. 섞기(한쪽이 모자라면 다른 쪽으로 채움)
     * → 4. 게시물을 한 번에 읽어 섞은 순서대로 맞춤 → 5. 줄기별로 쓴 만큼만 cursor를 넘김
     * 취향을 고른 적 없으면 취향 줄기가 비어 지금과 같은 최신순이 됨
     */
    @Override
    @Transactional(readOnly = true)
    public FeedPage getRecommendedFeedsInRegions(Long userId, RegionFilter regions, RecommendedCursor cursor, int limit) {
        if (!regions.isEmpty()) {
            ensureKnown(regions);
        }
        List<Long> excluded = excludedFromRecommended(userId);
        List<String> categories = userInterestUseCase.getPlaceCategories(userId);
        List<Long> taste = recommendationQueryPort.findTasteFeedIds(userId, excluded, categories, regions, cursor.taste(), limit + 1);
        List<Long> explore = recommendationQueryPort.findExploreFeedIds(userId, excluded, categories, regions, cursor.explore(), limit + 1);

        RecommendationMixer.Mixed mixed = RecommendationMixer.mix(taste, explore, limit);
        Map<Long, Feed> byId = feedRepository.findAllByIds(mixed.ids()).stream()
                .collect(Collectors.toMap(Feed::getId, Function.identity()));
        List<Feed> feeds = mixed.ids().stream().map(byId::get).filter(Objects::nonNull).toList();
        if (!mixed.hasNext()) {
            return new FeedPage(feeds, null, false);
        }
        return new FeedPage(feeds, new RecommendedCursor(
                nextPosition(byId, taste, mixed.tasteUsed(), cursor.taste()),
                nextPosition(byId, explore, mixed.exploreUsed(), cursor.explore())), true);
    }

    // 줄기에서 쓴 마지막 글 다음 위치. 쓴 글이 없으면 이전 위치 그대로.
    // 두 쿼리 사이에 글이 지워져 못 읽은 글은 건너뛰고, 쓴 글 중 살아 있는 마지막 글 다음으로 넘김
    // (그 뒤의 쓴 글은 모두 지워진 글이라 다시 나오지 않음). 쓴 글이 모두 지워졌으면 이전 위치를 유지함 (돌려준 글이 없어 중복도 없음)
    static FeedCursor nextPosition(Map<Long, Feed> byId, List<Long> ids, int used, FeedCursor previous) {
        for (int i = used - 1; i >= 0; i--) {
            Feed feed = byId.get(ids.get(i));
            if (feed != null) {
                return FeedCursor.after(feed);
            }
        }
        return previous;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeedPlaceGroup> getRecommendedFeedPlacesInRegions(Long userId, RegionFilter regions) {
        if (regions.isEmpty()) {
            return groupByPlace(feedPlaceQueryPort.findRecommendedFeedPlaces(userId));
        }
        ensureKnown(regions);
        return groupByPlace(feedPlaceQueryPort.findRecommendedFeedPlacesInRegions(userId, regions));
    }

    // 시/도만 맞고 없는 시군구("서울특별시 없는구")는 빈 목록 대신 400 (#122)
    private void ensureKnown(RegionFilter regions) {
        if (!feedRegionQueryPort.allKnown(regions)) {
            throw new BusinessException(FeedErrorCode.FEED_INVALID_REGION);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public FeedPage getFollowingFeeds(Long userId, FeedCursor cursor, int limit) {
        // 1. 팔로우 목록은 social in-port로 받음 (follows 테이블을 feed가 직접 읽지 않음, blueprint 6.1)
        // → 2. 내 글 전부 + 팔로우한 사람의 PUBLIC, FOLLOWERS를 최신순으로
        // 요청마다 새로 받아서 팔로우를 끊으면 다음 요청부터 바로 빠짐
        // 차단하면 팔로우가 끊기지만(#179), 혹시 팔로우가 남아 있어도 차단 사이인 회원은 팔로우 목록에서 빼서 글이 안 보이게 함
        Set<Long> blocked = Set.copyOf(relationQueryUseCase.blockedUserIds(userId));
        List<Long> followees = relationQueryUseCase.getFollowingIds(userId).stream()
                .filter(id -> !blocked.contains(id))
                .toList();
        // 활동 중이 아닌 회원(탈퇴 유예 · 정지 등)의 글은 팔로우하고 있어도 뺌 (#103). 내 글은 내 상태와 관계없이 보임
        Set<Long> inactive = authorStatus.inactiveAmong(followees);
        List<Long> followeeIds = followees.stream().filter(id -> !inactive.contains(id)).toList();
        List<Feed> feeds = feedRepository.findFollowingFeeds(userId, followeeIds, cursor, limit + 1);
        return toPage(feeds, limit);
    }

    @Override
    @Transactional
    public Feed createFeed(CreateFeedCommand command) {
        // userId는 Controller에서 @CurrentUser로 꺼내 command에 담아 넘어옴
        // 1. 사진 확인 → 2. 항목(사진 · 텍스트)별 장소 확인(공개 id → 내부 id) → 3. 본문 · 항목 확인(도메인) → 4. 저장
        ensurePhotosAttachable(command.getUserId(), command.getMediaFileIds(), null);
        List<FeedItemDraft> items = toDrafts(command.getUserId(), command.getItems());
        Feed feed = Feed.create(command.getUserId(), command.getContent(), command.getVisibility(),
                command.isSplitContent(), items);
        Feed saved = feedRepository.save(feed);
        // 같은 트랜잭션이라 저장이 실패하면 게시물 수도 늘지 않음. 나만 보기 글은 세지 않음 (#233)
        if (saved.countsInProfile()) {
            userCounterUseCase.incrementFeedCount(command.getUserId());
        }
        return saved;
    }

    @Override
    @Transactional
    public Feed updateFeed(Long feedId, Long userId, UpdateFeedCommand command) {
        Feed feed = feedRepository.findByIdForUpdate(feedId);
        // 1. 볼 수 있는 글인지 → 2. 본인 글인지. 1번이 없으면 남의 비공개 글에 403이 나가서 글이 있다는 게 드러남
        feed.ensureReadable(relationQueryUseCase.relationOf(userId, feed.getUserId()), false);
        if (!feed.getUserId().equals(userId)) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_OWNER);
        }
        // 3. 사진 확인 (본인 글인지 먼저 봐야 남의 글에 사진 오류로 응답하지 않음)
        ensurePhotosAttachable(userId, command.getMediaFileIds(), feed);
        // 4. 항목별 장소 확인. 수정은 항목과 장소를 통째로 다시 보내므로, 이미 붙어 있던 장소도 지금 연결할 수 있어야 됨
        //    (그새 삭제되거나 남의 비공개가 된 장소는 빼고 다시 보내야 저장됨)
        List<FeedItemDraft> items = toDrafts(userId, command.getItems());
        // 5. 공개 범위가 나만 보기 ↔ 그 밖으로 바뀌면 게시물 수를 맞춤 (#233). 게시물 행을 잠근 채라 동시 수정에도 한 번만 바뀜
        boolean countedBefore = feed.countsInProfile();
        feed.update(command.getContent(), command.getVisibility(), command.isSplitContent(), items);
        Feed saved = feedRepository.save(feed);
        if (!countedBefore && feed.countsInProfile()) {
            userCounterUseCase.incrementFeedCount(userId);
        } else if (countedBefore && !feed.countsInProfile()) {
            userCounterUseCase.decrementFeedCount(userId);
        }
        return saved;
    }

    @Override
    @Transactional
    public void deleteFeed(Long feedId, Long userId) {
        Feed feed = feedRepository.findByIdForUpdate(feedId);
        // 수정과 같은 순서: 볼 수 있는 글인지 → 본인 글인지
        feed.ensureReadable(relationQueryUseCase.relationOf(userId, feed.getUserId()), false);
        if (!feed.getUserId().equals(userId)) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_OWNER);
        }
        // 본인이 직접 지우는 게시물은 하드 삭제함. 댓글, 반응, 사진과 장소 연결은 V4의 ON DELETE CASCADE로 같이 지워짐
        // 신고된 게시물은 신고 접수 때 저장한 스냅샷이 남아 관리자가 내용을 확인할 수 있음
        // 탈퇴 회원의 게시물은 30일 유예 뒤 소프트 삭제(deleted_at)하는 별도 정책 (#103)
        feedRepository.deleteById(feedId);
        // 게시물 행을 잠그고 지워서, 같은 게시물을 동시에 두 번 지워도 두 번째는 404라 한 번만 줄어듦
        // 나만 보기 글은 처음부터 세지 않았으므로 줄이지 않음 (#233)
        if (feed.countsInProfile()) {
            userCounterUseCase.decrementFeedCount(feed.getUserId());
        }
    }

    @Override
    @Transactional
    public void deleteAllOf(Long userId) {
        int counted = feedRepository.softDeleteAllOf(userId, OffsetDateTime.now(ZoneOffset.UTC));
        if (counted > 0) {
            userCounterUseCase.decrementFeedCountBy(userId, counted);
        }
        feedRepository.deletePhotoLinksOf(userId);
    }

    @Override
    @Transactional
    public void unlinkPlace(long placeId) {
        feedRepository.unlinkPlace(placeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeedPlaceGroup> getFeedPlaces(String tab, Long userId) {
        // tab 값 검증: recommended·following 외 값은 400 반환
        if (!tab.equals("recommended") && !tab.equals("following")) {
            throw new BusinessException(FeedErrorCode.INVALID_TAB);
        }

        // 비로그인(userId=null) + following 탭: 팔로우 목록이 없으므로 쿼리 없이 빈 목록 반환
        if (tab.equals("following") && userId == null) {
            return List.of();
        }

        // 탭별로 피드-장소 조인 행 목록 조회 (크로스모듈 쿼리 → FeedPlaceQueryPort 경유)
        List<FeedPlaceSummary> rows = tab.equals("following")
                ? feedPlaceQueryPort.findFollowingFeedPlaces(userId)
                : feedPlaceQueryPort.findRecommendedFeedPlaces(userId);

        return groupByPlace(rows);
    }

    /** 지도 범위 게시물 장소 한 번에 읽는 최대 행 수 (장소별로 묶기 전, 피드 지도와 같음) */
    static final int FEED_PLACES_IN_BOUNDS_LIMIT = 500;

    @Override
    @Transactional(readOnly = true)
    public List<FeedPlaceGroup> getFeedPlacesInBounds(long userId, BoundingBox box, String category) {
        if (box.isTooLarge()) {
            throw new BusinessException(FeedErrorCode.BOUNDS_TOO_LARGE);
        }
        String normalized = category == null || category.isBlank() ? null : category.strip();
        return groupByPlace(feedPlaceQueryPort.findReadableFeedPlacesInBounds(userId, box, normalized, FEED_PLACES_IN_BOUNDS_LIMIT));
    }

    private static List<FeedPlaceGroup> groupByPlace(List<FeedPlaceSummary> rows) {
        // placeId 기준으로 그룹핑 → 장소별 피드 ID 목록 생성 (LinkedHashMap으로 최신 피드 순서 유지)
        Map<Long, List<FeedPlaceSummary>> grouped = rows.stream()
                .collect(Collectors.groupingBy(FeedPlaceSummary::getPlaceId, LinkedHashMap::new, Collectors.toList()));

        return grouped.entrySet().stream()
                .map(entry -> {
                    List<FeedPlaceSummary> group = entry.getValue();
                    List<String> feedIds = group.stream()
                            .map(FeedPlaceSummary::getFeedPublicId)
                            .distinct()
                            .toList();
                    return new FeedPlaceGroup(group.getFirst(), feedIds);
                })
                .toList();
    }

    /** 프로필 방문 지도 한 번에 읽는 최대 행 수 (장소별로 묶기 전, 피드 지도와 같음) */
    static final int USER_FEED_PLACES_LIMIT = 500;

    @Override
    @Transactional(readOnly = true)
    public List<FeedPlaceGroup> getUserFeedPlaces(String username, long viewerUserId) {
        Long ownerUserId = userQueryUseCase.findIdByUsername(username);
        List<String> visible = visibleTo(viewerUserId, ownerUserId, username).stream().map(Visibility::name).toList();
        // 차단 사이면 볼 수 있는 공개 범위가 없음 → 쿼리 없이 빈 목록 (IN ()는 SQL 오류)
        if (visible.isEmpty()) {
            return List.of();
        }
        return groupByPlace(feedPlaceQueryPort.findOwnerFeedPlaces(ownerUserId, visible, USER_FEED_PLACES_LIMIT));
    }

    @Override
    @Transactional(readOnly = true)
    public FeedPage getUserFeeds(String username, Long viewerUserId, FeedCursor cursor, int limit) {
        // username으로 사용자 id 조회 — 없으면 UserQueryUseCase가 404 던짐
        Long ownerUserId = userQueryUseCase.findIdByUsername(username);

        // 보는 사람과의 관계로 보여 줄 공개 범위를 고름 (단건 열람과 같은 Visibility.allows 규칙)
        // 본인 OWNER → 전체, 팔로워 FOLLOWER → PUBLIC과 FOLLOWERS, 그 외와 비로그인 → PUBLIC
        List<Feed> feeds = feedRepository.findByOwner(ownerUserId, visibleTo(viewerUserId, ownerUserId, username), cursor, limit + 1);
        return toPage(feeds, limit);
    }

    // 프로필 게시물 · 방문 지도에서 보는 사람에게 보여 줄 게시물 공개 범위 (차단 사이면 빈 집합)
    private Set<Visibility> visibleTo(Long viewerUserId, Long ownerUserId, String username) {
        ViewerRelation relation = relationQueryUseCase.relationOf(viewerUserId, ownerUserId);
        // 남의 프로필이면 프로필 조회와 같은 기준으로 활동 중인 회원만 (#103). 탈퇴 유예 · 정지 등은 404 USER_NOT_FOUND
        // 본인은 자기 상태와 관계없이 자기 글을 봄
        if (relation != ViewerRelation.OWNER) {
            userQueryUseCase.getActiveByUsername(username);
        }
        return Arrays.stream(Visibility.values())
                .filter(visibility -> visibility.allows(relation))
                .collect(Collectors.toUnmodifiableSet());
    }

    // limit+1개 조회 결과로 FeedPage 생성 (hasNext, nextCursor 계산)
    private FeedPage toPage(List<Feed> feeds, int limit) {
        boolean hasNext = feeds.size() > limit;
        List<Feed> result = hasNext ? feeds.subList(0, limit) : feeds;
        // 다음 페이지는 이번 페이지 마지막 글 다음부터 (작성 시각 + 공개 id, 숫자 id를 밖에 내지 않음, #200)
        FeedCursor nextCursor = hasNext ? FeedCursor.after(result.get(result.size() - 1)) : null;
        return new FeedPage(result, nextCursor, hasNext);
    }

    // 게시물에 연결할 사진 확인: 1. 중복(400) → 2. 본인 · 업로드 확인 완료 사진인지(media, 사진 행 잠금) → 3. 다른 게시물에서 쓰는지(409)
    // 2번에서 잠근 사진 행은 이 트랜잭션이 끝날 때까지 잠겨서, 같은 사진으로 동시에 들어온 다른 요청은 3번에서 막힘
    private void ensurePhotosAttachable(Long userId, List<Long> mediaFileIds, Feed existingFeed) {
        if (mediaFileIds == null || mediaFileIds.isEmpty()) {
            return;
        }
        if (mediaFileIds.stream().distinct().count() != mediaFileIds.size()) {
            throw new BusinessException(FeedErrorCode.FEED_PHOTO_DUPLICATED);
        }
        Set<Long> retained = existingFeed == null ? Set.of() : existingFeed.getPhotos().stream()
                .map(FeedPhoto::getMediaFileId).collect(Collectors.toSet());
        List<Long> newPhotos = mediaFileIds.stream().filter(id -> !retained.contains(id)).toList();
        if (newPhotos.isEmpty()) {
            return;
        }
        mediaAttachmentUseCase.ensureAttachable(userId, newPhotos);
        if (feedRepository.existsPhotoInOtherFeed(newPhotos, existingFeed == null ? null : existingFeed.getId())) {
            throw new BusinessException(FeedErrorCode.FEED_PHOTO_IN_USE);
        }
    }

    /**
     * 요청 항목 → 도메인 항목 (장소 공개 id → 내부 id, 장소 없는 항목은 null) (#214 · #308)
     * 1. 사진 · 텍스트에 붙인 장소를 모아 place in-port로 한 번에 확인 (없는 장소 · 삭제된 장소 · 남의 비공개 장소가 하나라도 있으면 404)
     * → 2. 항목 순서대로 바꿈. 같은 장소를 여러 항목에 붙여도 됨 (게시물 장소에는 한 번만)
     */
    private List<FeedItemDraft> toDrafts(Long userId, List<FeedItemInput> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<UUID> linked = items.stream().map(FeedItemInput::placeId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, Long> internal = linked.isEmpty() ? Map.of() : placeLinkUseCase.resolveLinkable(userId, linked);
        return items.stream()
                .map(i -> new FeedItemDraft(i.type(), i.mediaFileId(), i.placeId() == null ? null : internal.get(i.placeId()), i.text()))
                .toList();
    }
}
