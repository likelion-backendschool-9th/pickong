package com.pickong.feed.application.dto;

/**
 * 북마크 목록의 한 줄 (#420)
 *
 * @param feedId   게시물 id
 * @param position 다음 페이지 위치. createdAt은 게시물 작성 시각이 아니라 북마크한 시각, publicId는 게시물 공개 id
 */
public record BookmarkedFeedRef(Long feedId, FeedCursor position) {
}
