package com.pickong.feed.application.dto;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;

/**
 * 추천 탭의 다음 페이지 위치 (#602). 취향 줄기와 탐색 줄기가 각자 어디까지 읽었는지를 함께 담음
 * 줄기마다 기존 FeedCursor(작성 시각 + 공개 id)라 숫자 id는 밖에 나가지 않음
 * 문자열은 "r.취향커서.탐색커서"이고, 아직 읽지 않은 줄기는 비워 둠. 형식이 틀리면 400 INVALID_CURSOR
 * 줄기가 하나뿐이던 때 받은 cursor(FeedCursor 문자열)도 받음: 두 줄기가 그 글 다음부터 읽음 (배포 전에 받은 cursor가 깨지지 않게)
 *
 * @param taste   취향 줄기 위치. 처음이면 null
 * @param explore 탐색 줄기 위치. 처음이면 null
 */
public record RecommendedCursor(FeedCursor taste, FeedCursor explore) implements PageCursor {

    private static final String PREFIX = "r.";
    private static final String SEPARATOR = ".";

    /** 첫 페이지 */
    public static RecommendedCursor first() {
        return new RecommendedCursor(null, null);
    }

    @Override
    public String encode() {
        return PREFIX + (taste == null ? "" : taste.encode()) + SEPARATOR + (explore == null ? "" : explore.encode());
    }

    /** 요청의 cursor 문자열 → 위치. 없거나 빈 값이면 첫 페이지 */
    public static RecommendedCursor decode(String raw) {
        if (raw == null || raw.isBlank()) {
            return first();
        }
        if (!raw.startsWith(PREFIX)) {
            // 줄기가 하나이던 때의 cursor
            FeedCursor legacy = FeedCursor.decode(raw);
            return new RecommendedCursor(legacy, legacy);
        }
        // 인코딩된 값에는 "."이 없으므로 정확히 두 조각이어야 함
        String[] parts = raw.substring(PREFIX.length()).split("\\.", -1);
        if (parts.length != 2) {
            throw new BusinessException(FeedErrorCode.INVALID_CURSOR);
        }
        return new RecommendedCursor(FeedCursor.decode(parts[0]), FeedCursor.decode(parts[1]));
    }
}
