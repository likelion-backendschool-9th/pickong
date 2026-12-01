package com.pickong.feed.application.service;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.dto.FeedSectionCommand;
import com.pickong.feed.application.dto.FeedPlaceGroup;
import com.pickong.feed.application.dto.FeedPlaceSummary;
import com.pickong.feed.application.dto.UpdateFeedCommand;
import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.feed.application.port.out.FeedPlaceQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedPhoto;
import com.pickong.feed.domain.model.FeedSectionDraft;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.port.in.UserCounterUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.util.Arrays;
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

    public FeedService(FeedRepository feedRepository,
                       FeedPlaceQueryPort feedPlaceQueryPort,
                       UserQueryUseCase userQueryUseCase,
                       RelationQueryUseCase relationQueryUseCase,
                       MediaAttachmentUseCase mediaAttachmentUseCase,
                       UserCounterUseCase userCounterUseCase,
                       PlaceLinkUseCase placeLinkUseCase) {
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
        List<Long> blocked = relationQueryUseCase.blockedUserIds(userId);
        List<Feed> feeds = feedRepository.findRecommendedFeeds(userId, blocked, cursor, limit + 1);
        return toPage(feeds, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedPage getFollowingFeeds(Long userId, FeedCursor cursor, int limit) {
        // 1. 팔로우 목록은 social in-port로 받음 (follows 테이블을 feed가 직접 읽지 않음, blueprint 6.1)
        // → 2. 내 글 전부 + 팔로우한 사람의 PUBLIC, FOLLOWERS를 최신순으로
        // 요청마다 새로 받아서 팔로우를 끊으면 다음 요청부터 바로 빠짐
        // 차단하면 팔로우가 끊기지만(#179), 혹시 팔로우가 남아 있어도 차단 사이인 회원은 팔로우 목록에서 빼서 글이 안 보이게 함
        Set<Long> blocked = Set.copyOf(relationQueryUseCase.blockedUserIds(userId));
        List<Long> followeeIds = relationQueryUseCase.getFollowingIds(userId).stream()
                .filter(id -> !blocked.contains(id))
                .toList();
        List<Feed> feeds = feedRepository.findFollowingFeeds(userId, followeeIds, cursor, limit + 1);
        return toPage(feeds, limit);
    }

    @Override
    @Transactional
    public Feed createFeed(CreateFeedCommand command) {
        // userId는 Controller에서 @CurrentUser로 꺼내 command에 담아 넘어옴
        // 0. 사진 수 → 1. 사진 확인 → 2. 카드별 장소 확인(공개 id → 내부 id) → 3. 카드 규칙 확인(Feed) → 4. 저장 (#308)
        ensurePhotoCount(command.getMediaFileIds());
        ensurePhotosAttachable(command.getUserId(), command.getMediaFileIds(), null);
        List<FeedSectionDraft> sections = toDrafts(command.getUserId(), command.getSections());
        Feed feed = Feed.create(command.getUserId(), command.getContent(), command.getVisibility(),
                command.isSplitContent(), sections);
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
        // 3. 사진 확인 (본인 글인지 먼저 봐야 남의 글에 사진 오류로 응답하지 않음). 개수부터 봐서 많으면 잠그지 않음
        ensurePhotoCount(command.getMediaFileIds());
        ensurePhotosAttachable(userId, command.getMediaFileIds(), feed);
        // 4. 카드별 장소 확인. 수정은 카드를 통째로 다시 보내므로, 이미 붙어 있던 장소도 지금 연결할 수 있어야 됨
        //    (그새 삭제되거나 남의 비공개가 된 장소는 빼고 다시 보내야 저장됨)
        List<FeedSectionDraft> sections = toDrafts(userId, command.getSections());
        // 5. 공개 범위가 나만 보기 ↔ 그 밖으로 바뀌면 게시물 수를 맞춤 (#233). 게시물 행을 잠근 채라 동시 수정에도 한 번만 바뀜
        boolean countedBefore = feed.countsInProfile();
        feed.update(command.getContent(), command.getVisibility(), command.isSplitContent(), sections);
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

    @Override
    @Transactional(readOnly = true)
    public FeedPage getUserFeeds(String username, Long viewerUserId, FeedCursor cursor, int limit) {
        // username으로 사용자 id 조회 — 없으면 UserQueryUseCase가 404 던짐
        Long ownerUserId = userQueryUseCase.findIdByUsername(username);

        // 보는 사람과의 관계로 보여 줄 공개 범위를 고름 (단건 열람과 같은 Visibility.allows 규칙)
        // 본인 OWNER → 전체, 팔로워 FOLLOWER → PUBLIC과 FOLLOWERS, 그 외와 비로그인 → PUBLIC
        ViewerRelation relation = relationQueryUseCase.relationOf(viewerUserId, ownerUserId);
        Set<Visibility> visible = Arrays.stream(Visibility.values())
                .filter(visibility -> visibility.allows(relation))
                .collect(Collectors.toUnmodifiableSet());
        List<Feed> feeds = feedRepository.findByOwner(ownerUserId, visible, cursor, limit + 1);
        return toPage(feeds, limit);
    }

    // limit+1개 조회 결과로 FeedPage 생성 (hasNext, nextCursor 계산)
    private FeedPage toPage(List<Feed> feeds, int limit) {
        boolean hasNext = feeds.size() > limit;
        List<Feed> result = hasNext ? feeds.subList(0, limit) : feeds;
        // 다음 페이지는 이번 페이지 마지막 글 다음부터 (작성 시각 + 공개 id, 숫자 id를 밖에 내지 않음, #200)
        FeedCursor nextCursor = hasNext ? FeedCursor.after(result.get(result.size() - 1)) : null;
        return new FeedPage(result, nextCursor, hasNext);
    }

    /**
     * 사진 수 상한(게시물 전체 10장)을 사진 확인보다 먼저 봄 (#314 리뷰)
     * 카드마다 10장까지 받을 수 있어 최대 100장이 올 수 있는데, 확인(사진 행 잠금)부터 하면 다 잠근 뒤에야 거절해서
     * 같은 규칙을 도메인 Feed도 다시 확인함
     */
    private static void ensurePhotoCount(List<Long> mediaFileIds) {
        if (mediaFileIds.size() > Feed.MAX_PHOTOS) {
            throw new BusinessException(FeedErrorCode.FEED_PHOTO_LIMIT_EXCEEDED);
        }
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
     * 요청의 카드 → 도메인 카드 (장소 공개 id만 내부 id로 바꿈, 순서 · 본문 · 사진은 그대로, #308)
     * 장소 확인 규칙은 resolvePhotoPlaces와 같음 (없는 장소 · 삭제된 장소 · 남의 비공개 장소가 하나라도 있으면 404)
     */
    private List<FeedSectionDraft> toDrafts(Long userId, List<FeedSectionCommand> sections) {
        List<Long> placeIds = resolvePhotoPlaces(userId, sections.stream().map(FeedSectionCommand::placeId).toList());
        return java.util.stream.IntStream.range(0, sections.size())
                .mapToObj(i -> new FeedSectionDraft(placeIds.isEmpty() ? null : placeIds.get(i),
                        sections.get(i).content(), sections.get(i).mediaFileIds()))
                .toList();
    }

    /**
     * 사진별 장소 공개 id → 같은 순서의 내부 id (장소 없는 사진은 null)
     * 1. 붙인 장소만 모아 place in-port로 한 번에 확인 (없는 장소 · 삭제된 장소 · 남의 비공개 장소가 하나라도 있으면 404)
     * → 2. 사진 순서대로 내부 id로 바꿈. 같은 장소를 여러 사진에 붙여도 됨 (게시물 장소에는 한 번만)
     */
    private List<Long> resolvePhotoPlaces(Long userId, List<UUID> photoPlaceIds) {
        if (photoPlaceIds == null || photoPlaceIds.isEmpty()) {
            return List.of();
        }
        List<UUID> linked = photoPlaceIds.stream().filter(Objects::nonNull).toList();
        Map<UUID, Long> internal = placeLinkUseCase.resolveLinkable(userId, linked);
        return photoPlaceIds.stream().map(id -> id == null ? null : internal.get(id)).toList();
    }
}
