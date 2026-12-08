package com.pickong.feed.adapter.out.persistence.repository;

import com.pickong.feed.adapter.out.persistence.entity.FeedJpaEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import java.time.OffsetDateTime;
import org.springframework.data.repository.query.Param;

public interface FeedJpaRepository extends JpaRepository<FeedJpaEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FeedJpaEntity f where f.id = :id")
    Optional<FeedJpaEntity> findByIdForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FeedJpaEntity f where f.publicId = :publicId")
    Optional<FeedJpaEntity> findByPublicIdForUpdate(@Param("publicId") UUID publicId);

    // 공개 id → 내부 id만 (uk_feeds_public_id 인덱스, 행 전체를 읽지 않음, 잠그지 않음, #200)
    @Query("select f.id from FeedJpaEntity f where f.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") UUID publicId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE feeds SET hidden_at=:hiddenAt, updated_at=:now
             WHERE id=:id AND deleted_at IS NULL AND hidden_at IS NOT DISTINCT FROM :previous
            """, nativeQuery = true)
    int updateHiddenAt(@Param("id") long id, @Param("previous") OffsetDateTime previous,
            @Param("hiddenAt") OffsetDateTime hiddenAt, @Param("now") OffsetDateTime now);

    // 탈퇴 익명화 (#103): 한 문장으로 지우면서, 지운 글 중 게시물 수에 세던 글(나만 보기, 숨김 제외)만 셈
    @Query(value = """
            WITH deleted AS (
                UPDATE feeds SET deleted_at = :now, updated_at = :now
                 WHERE user_id = :userId AND deleted_at IS NULL
             RETURNING visibility, hidden_at)
            SELECT count(*) FROM deleted WHERE visibility <> 'PRIVATE' AND hidden_at IS NULL
            """, nativeQuery = true)
    int softDeleteAllByUserId(@Param("userId") Long userId, @Param("now") OffsetDateTime now);

    // 탈퇴 익명화 (#103): 사진 연결만 끊음. 연결이 끊긴 사진의 기록, 파일은 정리 작업(#171)이 지움
    @Modifying
    @Query(value = "DELETE FROM feed_photos WHERE feed_id IN (SELECT id FROM feeds WHERE user_id = :userId)", nativeQuery = true)
    void deletePhotoLinksByUserId(@Param("userId") Long userId);

    // 장소 삭제 (#508): 게시물 장소 연결을 지우고, 사진 · 텍스트 항목의 장소는 비움. 게시물 · 항목은 남음
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM feed_places WHERE place_id = :placeId", nativeQuery = true)
    void deleteFeedPlacesOf(@Param("placeId") long placeId);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE feed_photos SET place_id = NULL WHERE place_id = :placeId", nativeQuery = true)
    void clearPhotoPlace(@Param("placeId") long placeId);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE feed_notes SET place_id = NULL WHERE place_id = :placeId", nativeQuery = true)
    void clearNotePlace(@Param("placeId") long placeId);

    List<FeedJpaEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // 추천 탭: 다른 사람의 PUBLIC 게시물 최신순 (내 글 제외, 차단 사이인 회원 글 제외, 삭제·숨김 제외, cursor 없으면 첫 페이지)
    // viewerId가 null이면 제외할 사람 없이 PUBLIC 전체
    // excludedUserIds는 서비스가 social in-port로 받아 넘김 (user_blocks를 직접 읽지 않음, blueprint 6.1). 비면 어댑터가 없는 id 하나를 넣음
    // 순서와 다음 페이지는 (작성 시각, 공개 id) 묶음 비교 (#200). 묶음 비교는 JPQL에 없어 native로 씀
    // 이 형태라야 idx_feeds_list_created 인덱스를 그대로 탐 (A < x OR (A = x AND B < y)로 풀면 인덱스를 잘 못 탐)
    // 첫 페이지는 어댑터가 아주 먼 미래 값을 cursor로 넣어서 조건 하나로 처리함
    @Query(value = """
            SELECT f.* FROM feeds f
            WHERE f.visibility = 'PUBLIC'
              AND (CAST(:viewerId AS BIGINT) IS NULL OR f.user_id <> :viewerId)
              AND f.user_id NOT IN (:excludedUserIds)
              AND f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND (f.created_at, f.public_id) < (:cursorAt, :cursorId)
            ORDER BY f.created_at DESC, f.public_id DESC
            """, nativeQuery = true)
    List<FeedJpaEntity> findRecommendedFeeds(
            @Param("viewerId") Long viewerId,
            @Param("excludedUserIds") Collection<Long> excludedUserIds,
            @Param("cursorAt") OffsetDateTime cursorAt,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);

    // 팔로잉 탭: 내 글 전부 + 팔로우한 사람의 PUBLIC, FOLLOWERS 게시물 최신순 (삭제·숨김 제외)
    // 팔로우 목록(followeeIds)은 서비스가 social in-port로 받아 넘김. follows 테이블과 social 엔티티를 직접 읽지 않음 (blueprint 6.1)
    // followeeIds가 비면 IN 조건을 만들 수 없어서 어댑터가 findByOwnerAndVisibilities로 내 글만 조회함
    // 순서와 다음 페이지는 추천 탭과 같음 (#200). 회원별 인덱스 idx_feeds_list_user_created를 씀
    @Query(value = """
            SELECT f.* FROM feeds f
            WHERE (f.user_id = :viewerId
                   OR (f.user_id IN (:followeeIds) AND f.visibility IN ('PUBLIC', 'FOLLOWERS')))
              AND f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND (f.created_at, f.public_id) < (:cursorAt, :cursorId)
            ORDER BY f.created_at DESC, f.public_id DESC
            """, nativeQuery = true)
    List<FeedJpaEntity> findFollowingFeeds(
            @Param("viewerId") Long viewerId,
            @Param("followeeIds") List<Long> followeeIds,
            @Param("cursorAt") OffsetDateTime cursorAt,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);

    // like_count를 DB에서 직접 +1 — 동시 요청에서도 카운트 정확하게 유지됨
    @Modifying
    @Query("UPDATE FeedJpaEntity f SET f.likeCount = f.likeCount + 1 WHERE f.id = :feedId")
    void incrementLikeCount(@Param("feedId") Long feedId);

    // like_count -1, 단 0 미만으로 내려가지 않도록 조건 추가
    @Modifying
    @Query("UPDATE FeedJpaEntity f SET f.likeCount = f.likeCount - 1 WHERE f.id = :feedId AND f.likeCount > 0")
    void decrementLikeCount(@Param("feedId") Long feedId);

    @Modifying
    @Query("UPDATE FeedJpaEntity f SET f.bookmarkCount = f.bookmarkCount + 1 WHERE f.id = :feedId")
    void incrementBookmarkCount(@Param("feedId") Long feedId);

    @Modifying
    @Query("UPDATE FeedJpaEntity f SET f.bookmarkCount = f.bookmarkCount - 1 WHERE f.id = :feedId AND f.bookmarkCount > 0")
    void decrementBookmarkCount(@Param("feedId") Long feedId);

    // 프로필 피드: 특정 사용자의 게시물 중 공개 범위가 visibilities에 드는 것만 최신순 (삭제·숨김 제외)
    // visibilities는 보는 사람과의 관계로 서비스가 고름 (본인 전체, 팔로워 PUBLIC과 FOLLOWERS, 그 외 PUBLIC)
    // 순서와 다음 페이지는 추천 탭과 같음 (#200). 회원별 인덱스 idx_feeds_list_user_created를 씀
    @Query(value = """
            SELECT f.* FROM feeds f
            WHERE f.user_id = :ownerUserId
              AND f.visibility IN (:visibilities)
              AND f.deleted_at IS NULL
              AND f.hidden_at IS NULL
              AND (f.created_at, f.public_id) < (:cursorAt, :cursorId)
            ORDER BY f.created_at DESC, f.public_id DESC
            """, nativeQuery = true)
    List<FeedJpaEntity> findByOwnerAndVisibilities(
            @Param("ownerUserId") Long ownerUserId,
            @Param("visibilities") List<String> visibilities,
            @Param("cursorAt") OffsetDateTime cursorAt,
            @Param("cursorId") UUID cursorId,
            Pageable pageable);
}
