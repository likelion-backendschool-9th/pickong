package com.pickong.savedplace.adapter.out.persistence.query;

/**
 * 출처 게시물 · 컬렉션을 회원이 볼 수 있는지 판단하는 SQL 조건. 출처를 연결할 때(SavedPlaceTargetLookupAdapter)와
 * 응답에 출처 링크(refId)를 내보낼 때(SavedPlaceQueryAdapter) 같은 기준을 씁니다.
 * <p>
 * 기준은 Visibility.allows와 같습니다: PUBLIC은 모두, FOLLOWERS는 본인과 팔로워(follows), PRIVATE는 본인만.
 * savedplace는 feed · collection 모듈에 의존할 수 없어(6.2) 해당 규칙을 조회 SQL로 옮겨 둡니다.
 * 규칙이 바뀌면 이 파일도 함께 고칩니다.
 * <p>
 * 차단(#179): 둘 중 누구든 상대를 차단했으면(user_blocks 양방향) 본인 것이 아닌 한 공개 범위와 상관없이 볼 수 없음.
 * Visibility.allows(BLOCKED)와 같은 규칙. 출처 연결 · 기존 저장 장소의 refId · 출처 컬렉션 세 경우를
 * SavedPlaceCommandIntegrationTest에서 함께 검증함
 */
final class SourceVisibilitySql {

    private SourceVisibilitySql() {
    }

    /** 게시물(feeds, 작성자 user_id)을 {@code viewer}가 볼 수 있는지. 규칙은 {@link #readableBy(String, String, String)} */
    static String feedReadableBy(String alias, String viewer) {
        return readableBy(alias, "user_id", viewer);
    }

    /** 컬렉션(collections, 소유자 owner_id — V52)을 {@code viewer}가 볼 수 있는지. 규칙은 {@link #readableBy(String, String, String)} */
    static String collectionReadableBy(String alias, String viewer) {
        return readableBy(alias, "owner_id", viewer);
    }

    /**
     * {@code alias}의 visibility · 작성자(소유자)를 {@code viewer}(SQL 식) 기준으로 판단합니다.
     *
     * @param alias       feeds · collections 테이블 별칭
     * @param ownerColumn 작성자 컬럼 (feeds.user_id, collections.owner_id)
     * @param viewer      보는 회원 id의 SQL 식 (예: {@code :userId}, {@code s.user_id})
     */
    private static String readableBy(String alias, String ownerColumn, String viewer) {
        // 1. 본인 것 → 2. 차단 사이가 아니고 공개 범위가 맞으면 (PUBLIC, 팔로워인 FOLLOWERS)
        return """
                (%1$s.%3$s = %2$s
                 OR (NOT EXISTS (SELECT 1 FROM user_blocks ub
                                 WHERE (ub.blocker_id = %2$s AND ub.blocked_id = %1$s.%3$s)
                                    OR (ub.blocker_id = %1$s.%3$s AND ub.blocked_id = %2$s))
                     AND (%1$s.visibility = 'PUBLIC'
                          OR (%1$s.visibility = 'FOLLOWERS'
                              AND EXISTS (SELECT 1 FROM follows fw WHERE fw.follower_id = %2$s AND fw.followee_id = %1$s.%3$s)))))"""
                .formatted(alias, viewer, ownerColumn);
    }

    /**
     * 장소가 {@code viewer}가 볼 수 있는 게시물에 올라가 있는지 (#312).
     * 내 장소(CUSTOM)는 기본 비공개지만, 게시물에 올리면 그 게시물의 공개 범위(PUBLIC · FOLLOWERS · PRIVATE)를 따라 보입니다.
     * 게시물 장소(feed_places)와 사진별 장소(feed_photos.place_id) 둘 다 봅니다. 삭제된 게시물과
     * 숨김 게시물(작성자 제외)은 빼고, 공개 범위 · 차단은 {@link #feedReadableBy}와 같습니다.
     *
     * @param placeAlias places 테이블 별칭
     * @param viewer     보는 회원 id의 SQL 식
     */
    static String placeOnReadableFeed(String placeAlias, String viewer) {
        return """
                EXISTS (SELECT 1 FROM feeds vf
                         WHERE vf.deleted_at IS NULL
                           AND (vf.hidden_at IS NULL OR vf.user_id = %2$s)
                           AND (EXISTS (SELECT 1 FROM feed_places vfp WHERE vfp.feed_id = vf.id AND vfp.place_id = %1$s.id)
                                OR EXISTS (SELECT 1 FROM feed_photos vfh WHERE vfh.feed_id = vf.id AND vfh.place_id = %1$s.id))
                           AND %3$s)""".formatted(placeAlias, viewer, feedReadableBy("vf", viewer));
    }

    /**
     * 회원이 볼 수 있는 장소 (#312): 삭제되지 않았고, 공개 장소이거나 · 내가 만든 장소이거나 · 내가 볼 수 있는 게시물에 올라간 장소.
     * 지도 저장 대상 확인 · 내 저장 목록 · 장소 상세가 같은 기준을 씁니다.
     */
    static String placeVisibleTo(String placeAlias, String viewer) {
        return "(%1$s.deleted_at IS NULL AND (%1$s.visibility = 'PUBLIC' OR %1$s.owner_id = %2$s OR %3$s))"
                .formatted(placeAlias, viewer, placeOnReadableFeed(placeAlias, viewer));
    }

    /**
     * 유료 컬렉션({@code price})은 구매 기록(collection_purchases)이 생기기 전까지 작성자만 엽니다.
     * 연결할 때와 refId를 내보낼 때 같은 기준이라, 무료였다가 유료로 바뀐 컬렉션도 refId를 감춥니다.
     *
     * @param alias  collections 테이블 별칭
     * @param viewer 보는 회원 id의 SQL 식
     */
    static String collectionUnlockedFor(String alias, String viewer) {
        return "(%1$s.price IS NULL OR %1$s.owner_id = %2$s)".formatted(alias, viewer);
    }
}
