package com.pickong.feed.adapter.out.persistence;

import java.util.Optional;
import com.pickong.common.error.BusinessException;
import java.time.ZoneOffset;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.adapter.out.persistence.entity.FeedJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedPhotoJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedPlaceJpaEntity;
import com.pickong.feed.adapter.out.persistence.entity.FeedSectionJpaEntity;
import com.pickong.feed.adapter.out.persistence.repository.FeedJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedPhotoJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedPlaceJpaRepository;
import com.pickong.feed.adapter.out.persistence.repository.FeedSectionJpaRepository;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedPhoto;
import com.pickong.feed.domain.model.FeedPlace;
import com.pickong.feed.domain.model.FeedSection;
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
    // 장소 카드 (#308)
    private final FeedSectionJpaRepository feedSectionJpaRepository;

    public JpaFeedAdapter(FeedJpaRepository feedJpaRepository,
            FeedPhotoJpaRepository feedPhotoJpaRepository,
            FeedPlaceJpaRepository feedPlaceJpaRepository,
            FeedSectionJpaRepository feedSectionJpaRepository) {
        this.feedJpaRepository = feedJpaRepository;
        this.feedPhotoJpaRepository = feedPhotoJpaRepository;
        this.feedPlaceJpaRepository = feedPlaceJpaRepository;
        this.feedSectionJpaRepository = feedSectionJpaRepository;
    }

    @Override
    @Transactional
    public Feed save(Feed feed) {
        FeedJpaEntity saved = feedJpaRepository.save(FeedJpaEntity.from(feed));
        Long feedId = saved.getId();

        // 1. 기존 사진 · 장소 · 카드를 지움 (사진이 카드를 가리켜서 사진부터)
        feedPhotoJpaRepository.deleteAllByFeedId(feedId);
        feedPlaceJpaRepository.deleteAllByFeedId(feedId);
        feedSectionJpaRepository.deleteAllByFeedId(feedId);
        // IDENTITY 삽입보다 기존 관계 삭제를 먼저 반영해 같은 장소 재등록 · 카드 순서의 UNIQUE 충돌을 막습니다.
        feedJpaRepository.flush();
        // 2. 카드를 먼저 넣어 id를 받고 → 3. 사진은 자기 카드 순서(sectionOrder)로 카드 id를 찾아 넣음 (#308)
        List<FeedSectionJpaEntity> savedSections = feedSectionJpaRepository.saveAll(feed.getSections().stream()
                .map(section -> FeedSectionJpaEntity.of(feedId, section))
                .toList());
        Map<Integer, Long> sectionIdByOrder = savedSections.stream()
                .collect(Collectors.toMap(FeedSectionJpaEntity::getSortOrder, FeedSectionJpaEntity::getId));
        List<FeedPhoto> photos = feedPhotoJpaRepository.saveAll(feed.getPhotos().stream()
                .map(photo -> FeedPhotoJpaEntity.of(feedId, photo, sectionIdByOrder.get(photo.getSectionOrder())))
                .toList())
                .stream().map(photo -> photo.toDomain(orderOf(photo, savedSections))).toList();
        List<FeedPlace> places = feedPlaceJpaRepository.saveAll(feed.getPlaces().stream()
                .map(place -> FeedPlaceJpaEntity.of(feedId, place))
                .toList())
                .stream().map(FeedPlaceJpaEntity::toDomain).toList();

        return saved.toDomain(photos, places, savedSections.stream().map(FeedSectionJpaEntity::toDomain).toList());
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
        feedPlaceJpaRepository.deleteAllByFeedId(feedId);
        feedJpaRepository.deleteById(feedId);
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

    /** 사진 · 태그 장소 · 카드를 게시물 id 묶음으로 한 번에 읽어 N+1 조회를 피합니다. */
    private List<Feed> toDomain(List<FeedJpaEntity> feeds) {
        if (feeds.isEmpty()) {
            return List.of();
        }
        List<Long> feedIds = feeds.stream().map(FeedJpaEntity::getId).toList();
        List<FeedSectionJpaEntity> sectionRows = feedSectionJpaRepository.findAllByFeedIdInOrderBySortOrder(feedIds);
        Map<Long, List<FeedSection>> sections = sectionRows.stream()
                .collect(Collectors.groupingBy(FeedSectionJpaEntity::getFeedId,
                        Collectors.mapping(FeedSectionJpaEntity::toDomain, Collectors.toList())));
        Map<Long, List<FeedPhoto>> photos = feedPhotoJpaRepository.findAllByFeedIdInOrderBySortOrder(feedIds).stream()
                .collect(Collectors.groupingBy(FeedPhotoJpaEntity::getFeedId,
                        Collectors.mapping(photo -> photo.toDomain(orderOf(photo, sectionRows)), Collectors.toList())));
        Map<Long, List<FeedPlace>> places = feedPlaceJpaRepository.findAllByFeedIdIn(feedIds).stream()
                .collect(Collectors.groupingBy(FeedPlaceJpaEntity::getFeedId,
                        Collectors.mapping(FeedPlaceJpaEntity::toDomain, Collectors.toList())));
        return feeds.stream()
                .map(feed -> feed.toDomain(
                        photos.getOrDefault(feed.getId(), List.of()),
                        places.getOrDefault(feed.getId(), List.of()),
                        sections.getOrDefault(feed.getId(), List.of())))
                .toList();
    }

    /**
     * 사진이 속한 카드의 순서. 사진은 카드 id를, 도메인은 카드 순서를 씀
     * section_id는 NOT NULL + FK라 못 찾을 수 없음. 그래도 생기면 엉뚱한 카드에 붙이지 않고 바로 드러나게 예외 (#314 리뷰)
     */
    private static int orderOf(FeedPhotoJpaEntity photo, List<FeedSectionJpaEntity> sections) {
        return sections.stream()
                .filter(section -> section.getId().equals(photo.getSectionId()))
                .findFirst()
                .map(FeedSectionJpaEntity::getSortOrder)
                .orElseThrow(() -> new IllegalStateException(
                        "사진 " + photo.getId() + "의 카드(" + photo.getSectionId() + ")를 찾을 수 없음"));
    }
}
