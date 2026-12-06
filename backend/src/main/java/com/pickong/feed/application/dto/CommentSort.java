package com.pickong.feed.application.dto;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;

/**
 * 최상위 댓글 목록 정렬 (#225). 답글은 항상 오래된순
 * <ul>
 *   <li>OLDEST(기본): id 오름차순, 다음 페이지 = cursor보다 새로운 댓글. 입력창이 아래인 화면과 맞음</li>
 *   <li>NEWEST: id 내림차순, 다음 페이지 = cursor보다 오래된 댓글</li>
 * </ul>
 */
public enum CommentSort {
    OLDEST,
    NEWEST;

    /** 쿼리 값(oldest | newest, 대소문자 무시). 없으면 OLDEST, 그 밖의 값은 400 INVALID_COMMENT_SORT */
    public static CommentSort from(String value) {
        if (value == null || value.isBlank()) {
            return OLDEST;
        }
        return switch (value.strip().toLowerCase()) {
            case "oldest" -> OLDEST;
            case "newest" -> NEWEST;
            default -> throw new BusinessException(FeedErrorCode.INVALID_COMMENT_SORT);
        };
    }
}
