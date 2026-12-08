package com.pickong.feed.adapter.out.persistence;

import java.util.Optional;
import com.pickong.common.error.BusinessException;
import java.time.ZoneOffset;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.adapter.out.persistence.entity.FeedJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedNoteJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedPhotoJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedPlaceJpaEntity;
import com.pickong.feed.adapter.out.persistence.repository.FeedJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedNoteJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedPhotoJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedPlaceJpaRepository;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedNote;
import com.pickong.feed.domain.model.FeedPhoto;
import com.pickong.feed.domain.model.FeedPlace;
import com.pickong.common.domain.Visibility;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.util.UUID;

@Repository
public class JpaFeedAdapter implements FeedRepository {

    // 첫 페이지용 cursor: 9999년 + 가장 큰 UUID라 모든 글이 이 값보다 앞섬
    private static final FeedCursor FIRST_PAGE = new FeedCursor(
            OffsetDateTime.of(9999, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC), new UUID(-1L, -1L));
    @PersistenceContext
    private EntityManager entityManager;
    private final FeedJpaRepository feedJpaRepository;
    private final FeedPhotoJpaRepository feedPhotoJpaRepository;
    private final FeedPlaceJpaRepository feedPlaceJpaRepository;
    private final FeedNoteJpaRepository feedNoteJpaRepository;
    // 작성자 상태 (#103): users는 조회 어댑터만 읽으므로 그 포트로 받아 도메인에 채움 (blueprint 6.1)
    private final FeedAuthorStatusQueryPort authorStatus;

    public JpaFeedAdapter(FeedJpaRepository feedJpaRepository,
            FeedPhotoJpaRepository feedPhotoJpaRepository,
            FeedPlaceJpaRepository feedPlaceJpaRepository,
            FeedNoteJpaRepository feedNoteJpaRepository,
            FeedAuthorStatusQueryPort authorStatus) {
        this.authorStatus = authorStatus;
        this.feedJpaRepository = feedJpaRepository;
        this.feedPhotoJpaRepository = feedPhotoJpaRepository;
        this.feedPlaceJpaRepository = feedPlaceJpaRepository;
        this.feedNoteJpaRepository = feedNoteJpaRepository;
    }

    @Override
    @Transactional
    public Feed save(Feed feed) {
        FeedJpaEntity saved = feedJpaRepository.save(FeedJpaEntity.from(feed));
        Long feedId = saved.getId();

        feedPhotoJpaRepository.deleteAllByFeedId(feedId);
        feedNoteJpaRepository.deleteAllByFeedId(feedId);
        feedPlaceJpaRepository.deleteAllByFeedId(feedId);
        // IDENTITY 삽입보다 기존 관계 삭제를 먼저 반영해 같은 장소 · 같은 텍스트 순서 재등록의 UNIQUE 충돌을 막습니다.
        feedJpaRepository.flush();
        List<FeedPhoto> photos = feedPhotoJpaRepository.saveAll(feed.getPhotos().stream()
                .map(photo -> FeedPhotoJpaEntity.of(feedId, photo))
                .toList())
                .stream().map(FeedPhotoJpaEntity::toDomain).toList();
        List<FeedNote> notes = feedNoteJpaRepository.saveAll(feed.getNotes().stream()
                .map(note -> FeedNoteJpaEntity.of(feedId, note))
                .toList())
                .stream().map(FeedNoteJpaEntity::toDomain).toList();
        List<FeedPlace> places = feedPlaceJpaRepository.saveAll(feed.getPlaces().stream()
                .map(place -> FeedPlaceJpaEntity.of(feedId, place))
                .toList())
                .stream().map(FeedPlaceJpaEntity::toDomain).toList();

        return saved.toDomain(photos, notes, places);
    }

    @Override
    public List<Feed> findRecommendedFeeds(Long viewerId, Collection<Long> excludedUserIds, FeedCursor cursor, int limit) {
        FeedCursor from = orFirstPage(cursor);
        return toDomain(feedJpaRepository.findRecommendedFeeds(
                viewerId, ExcludedIds.orNone(excludedUserIds), from.createdAt(), from.publicId(), PageRequest.of(0, limit)));
    }

    @Override
    public List<Feed> findFollowingFeeds(Long viewerId, List<Long> followeeIds, FeedCursor cursor, int limit) {
        // 비로그인이면 볼 팔로잉 피드가 없음
        if (viewerId == null) {
            return List.of();
        }
        // 아무도 팔로우하지 않으면 빈 IN 조건을 만들 수 없어서 내 글만 조회 (본인은 모든 공개 범위)
        if (followeeIds == null || followeeIds.isEmpty()) {
            return findByOwner(viewerId, EnumSet.allOf(Visibility.class), cursor, limit);
        }
        FeedCursor from = orFirstPage(cursor);
        return toDomain(feedJpaRepository.findFollowingFeeds(
                viewerId, followeeIds, from.createdAt(), from.publicId(), PageRequest.of(0, limit)));
    }

    @Override
    public Feed findById(Long feedId) {
        FeedJpaEntity entity = feedJpaRepository.findById(feedId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        return toDomain(List.of(entity)).getFirst();
    }

    @Override
    public List<Feed> findAllByIds(Collection<Long> feedIds) {
        if (feedIds.isEmpty()) {
            return List.of();
        }
        return toDomain(feedJpaRepository.findAllById(feedIds));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Feed findByIdForUpdate(Long feedId) {
        return locked(feedJpaRepository.findByIdForUpdate(feedId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND)));
    }

    @Override
    public Optional<Long> findIdByPublicId(UUID publicId) {
        return feedJpaRepository.findIdByPublicId(publicId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Feed findByPublicIdForUpdate(UUID publicId) {
        return locked(feedJpaRepository.findByPublicIdForUpdate(publicId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND)));
    }

    private Feed locked(FeedJpaEntity entity) {
        // 같은 트랜잭션에서 이미 읽은 행도 잠금 이후의 최신 상태로 판단합니다.
        entityManager.refresh(entity);
        return toDomain(List.of(entity)).getFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean updateHiddenAt(long feedId, OffsetDateTime previous, OffsetDateTime hiddenAt, OffsetDateTime now) {
        return feedJpaRepository.updateHiddenAt(feedId, previous, hiddenAt, now) == 1;
    }

    @Override
    public boolean existsPhotoInOtherFeed(java.util.Collection<Long> mediaFileIds, Long exceptFeedId) {
        return !mediaFileIds.isEmpty() && feedPhotoJpaRepository.existsInOtherFeed(mediaFileIds, exceptFeedId);
    }

    @Override
    @Transactional
    public void deleteById(Long feedId) {
        // 존재하지 않는 feedId 삭제 시 404 반환
        if (!feedJpaRepository.existsById(feedId)) {
            throw new BusinessException(FeedErrorCode.FEED_NOT_FOUND);
        }
        feedPhotoJpaRepository.deleteAllByFeedId(feedId);
        feedNoteJpaRepository.deleteAllByFeedId(feedId);
        feedPlaceJpaRepository.deleteAllByFeedId(feedId);
        feedJpaRepository.deleteById(feedId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int softDeleteAllOf(Long ownerUserId, OffsetDateTime now) {
        return feedJpaRepository.softDeleteAllByUserId(ownerUserId, now);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deletePhotoLinksOf(Long ownerUserId) {
        feedJpaRepository.deletePhotoLinksByUserId(ownerUserId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void unlinkPlace(long placeId) {
        feedJpaRepository.deleteFeedPlacesOf(placeId);
        feedJpaRepository.clearPhotoPlace(placeId);
        feedJpaRepository.clearNotePlace(placeId);
    }

    @Override
    public void incrementLikeCount(Long feedId) {
        feedJpaRepository.incrementLikeCount(feedId);
    }

    @Override
    public void decrementLikeCount(Long feedId) {
        feedJpaRepository.decrementLikeCount(feedId);
    }

    @Override
    public void incrementBookmarkCount(Long feedId) {
        feedJpaRepository.incrementBookmarkCount(feedId);
    }

    @Override
    public void decrementBookmarkCount(Long feedId) {
        feedJpaRepository.decrementBookmarkCount(feedId);
    }

    @Override
    public List<Feed> findByOwner(Long ownerUserId, Set<Visibility> visibilities, FeedCursor cursor, int limit) {
        FeedCursor from = orFirstPage(cursor);
        return toDomain(feedJpaRepository.findByOwnerAndVisibilities(
                ownerUserId, names(visibilities), from.createdAt(), from.publicId(), PageRequest.of(0, limit)));
    }

    // 첫 페이지(cursor 없음)는 어떤 글보다 "뒤"인 값으로 바꿔 다음 페이지와 같은 조건 하나로 읽음 (#200)
    // cursor IS NULL OR ... 로 쓰면 PostgreSQL이 인덱스를 잘 못 타서 이렇게 함
    private static FeedCursor orFirstPage(FeedCursor cursor) {
        return cursor != null ? cursor : FIRST_PAGE;
    }

    // feeds.visibility 컬럼은 문자열이라 enum 이름으로 바꿔서 넘김
    private static List<String> names(Set<Visibility> visibilities) {
        return visibilities.stream().map(Visibility::name).toList();
    }

    /** 사진 · 태그 장소를 게시물 id 묶음으로 한 번에 읽어 N+1 조회를 피합니다. */
    private List<Feed> toDomain(List<FeedJpaEntity> feeds) {
        if (feeds.isEmpty()) {
            return List.of();
        }
        List<Long> feedIds = feeds.stream().map(FeedJpaEntity::getId).toList();
        Map<Long, List<FeedPhoto>> photos = feedPhotoJpaRepository.findAllByFeedIdInOrderBySortOrder(feedIds).stream()
                .collect(Collectors.groupingBy(FeedPhotoJpaEntity::getFeedId,
                        Collectors.mapping(FeedPhotoJpaEntity::toDomain, Collectors.toList())));
        Map<Long, List<FeedNote>> notes = feedNoteJpaRepository.findAllByFeedIdInOrderBySortOrder(feedIds).stream()
                .collect(Collectors.groupingBy(FeedNoteJpaEntity::getFeedId,
                        Collectors.mapping(FeedNoteJpaEntity::toDomain, Collectors.toList())));
        Map<Long, List<FeedPlace>> places = feedPlaceJpaRepository.findAllByFeedIdIn(feedIds).stream()
                .collect(Collectors.groupingBy(FeedPlaceJpaEntity::getFeedId,
                        Collectors.mapping(FeedPlaceJpaEntity::toDomain, Collectors.toList())));
        // 작성자 상태 (#103): 한 번에 묻고, 활동 중이 아닌 작성자의 글에 표시 → Feed.ensureReadable이 남에게 404
        Set<Long> inactiveAuthors = authorStatus.inactiveAmong(feeds.stream().map(FeedJpaEntity::getUserId).toList());
        return feeds.stream()
                .map(feed -> {
                    Feed domain = feed.toDomain(
                            photos.getOrDefault(feed.getId(), List.of()),
                            notes.getOrDefault(feed.getId(), List.of()),
                            places.getOrDefault(feed.getId(), List.of()));
                    if (inactiveAuthors.contains(feed.getUserId())) {
                        domain.markAuthorInactive();
                    }
                    return domain;
                })
                .toList();
    }
}
