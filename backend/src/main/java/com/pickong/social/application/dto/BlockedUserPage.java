package com.pickong.social.application.dto;

import java.util.List;

/**
 * 차단 목록 한 페이지 (최근에 차단한 순)
 *
 * @param nextCursor 다음 페이지를 부를 때 넘길 값 (마지막 행의 차단 id). 더 없으면 null
 */
public record BlockedUserPage(List<BlockedUser> users, Long nextCursor, boolean hasNext) {
}
