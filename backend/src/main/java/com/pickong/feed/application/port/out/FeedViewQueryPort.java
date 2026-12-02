package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedPhotoRef;
import com.pickong.feed.application.dto.FeedViewNote;
import com.pickong.feed.application.dto.FeedViewPlace;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 화면용 게시물 정보 조회 포트. users · media_files · places 등 다른 모듈 테이블을 읽음
 * 구현: feed.adapter.out.persistence.query.FeedViewQueryAdapter (blueprint 6.1)
 */
public interface FeedViewQueryPort {

    // 작성자 users.id → 요약
    Map<Long, FeedAuthor> findAuthors(Collection<Long> userIds);

    // 게시물 id → 업로드가 끝난 사진 (sort_order 순서) + 사진별 장소 공개 id (보는 사람이 볼 수 있는 장소만, 아니면 null)
    // 주소 대신 storage key를 돌려줌. 서비스가 서명 주소로 바꿈 (#231)
    Map<Long, List<FeedPhotoRef>> findPhotos(Collection<Long> feedIds, Long viewerId);
    // 게시물 id → 포스트잇 (sort_order 순서) + 장소 공개 id (사진별 장소와 같은 기준, #308)
    Map<Long, List<FeedViewNote>> findNotes(Collection<Long> feedIds, Long viewerId);

    // 게시물 id → 연결된 장소 (삭제되지 않았고, 공개이거나 보는 사람 소유인 장소만)
    Map<Long, List<FeedViewPlace>> findPlaces(Collection<Long> feedIds, Long viewerId);

    // 게시물 id → 댓글 수 (삭제 · 숨김을 뺀 댓글과 답글). 댓글이 없는 게시물은 빠짐 (#184)
    // feeds.comment_count는 아무도 갱신하지 않아 쓰지 않고, 보여 줄 때마다 실제 개수를 셈
    Map<Long, Long> findCommentCounts(Collection<Long> feedIds);

    // 보는 사람이 좋아요한 게시물 id
    Set<Long> findLikedFeedIds(long viewerId, Collection<Long> feedIds);

    // 보는 사람이 북마크한 게시물 id
    Set<Long> findBookmarkedFeedIds(long viewerId, Collection<Long> feedIds);
}
