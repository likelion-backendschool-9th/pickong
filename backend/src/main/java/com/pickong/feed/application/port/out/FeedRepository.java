package com.pickong.feed.application.port.out;

import java.util.Optional;
import com.pickong.common.domain.Visibility;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.model.Feed;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.time.OffsetDateTime;
import java.util.UUID;

public interface FeedRepository {
    Feed save(Feed feed);

    // 아래 목록 조회는 모두 cursor 이후를 최신순으로 limit개 (서비스가 hasNext 판별용으로 limit+1을 넘김)

    /**
     * 추천 탭: 다른 사람의 PUBLIC 게시물. viewerId의 글은 빼고, null이면 PUBLIC 전체
     * excludedUserIds(차단 사이인 회원)의 글도 뺌. 비어 있으면 빼지 않음
     */
    List<Feed> findRecommendedFeeds(Long viewerId, Collection<Long> excludedUserIds, FeedCursor cursor, int limit);

    /** 팔로잉 탭: viewerId의 글 전부 + followeeIds의 PUBLIC, FOLLOWERS 게시물 */
    List<Feed> findFollowingFeeds(Long viewerId, List<Long> followeeIds, FeedCursor cursor, int limit);

    Feed findById(Long feedId);

    /** 여러 게시물을 사진 · 텍스트 항목과 함께 한 번에 읽음. 없는 id는 빼고, 삭제된 게시물도 그대로 줌 (순서 보장 없음) */
    List<Feed> findAllByIds(Collection<Long> feedIds);

    Feed findByIdForUpdate(Long feedId);

    Feed findByPublicIdForUpdate(UUID publicId);

    // 공개 id → 내부 id. 없으면 빈 값 (삭제 · 숨김 여부와 상관없이 행이 있으면 돌려줌, #200)
    Optional<Long> findIdByPublicId(UUID publicId);

    boolean updateHiddenAt(long feedId, OffsetDateTime previous, OffsetDateTime hiddenAt, OffsetDateTime now);

    void deleteById(Long feedId);

    /**
     * ownerUserId의 아직 지우지 않은 게시물을 모두 소프트 삭제(deleted_at)함 (#103)
     *
     * @return 이번에 지운 글 중 프로필 "게시물 N"에 세던 글 수 (Feed.countsInProfile과 같은 기준)
     */
    int softDeleteAllOf(Long ownerUserId, OffsetDateTime now);

    // ownerUserId의 모든 게시물에서 사진 연결(feed_photos, 한마디 포함)을 지움. 사진 파일은 정리 작업이 지움 (#103)
    void deletePhotoLinksOf(Long ownerUserId);

    // 장소 삭제 (#508): 모든 게시물에서 이 장소 연결을 뺌. feed_places 행은 지우고, feed_photos · feed_notes의 place_id는 NULL로
    void unlinkPlace(long placeId);

    // 사진 중 하나라도 다른 게시물(exceptFeedId 제외, 새 게시물이면 null)에 이미 연결됐는지
    boolean existsPhotoInOtherFeed(java.util.Collection<Long> mediaFileIds, Long exceptFeedId);

    // 좋아요 수 증가 · 감소 (동시 요청 안전하게 DB에서 직접 연산)
    void incrementLikeCount(Long feedId);
    void decrementLikeCount(Long feedId);

    // 북마크 수 증가 · 감소
    void incrementBookmarkCount(Long feedId);
    void decrementBookmarkCount(Long feedId);

    /** 프로필 피드: ownerUserId의 게시물 중 공개 범위가 visibilities에 드는 것 */
    List<Feed> findByOwner(Long ownerUserId, Set<Visibility> visibilities, FeedCursor cursor, int limit);
}
