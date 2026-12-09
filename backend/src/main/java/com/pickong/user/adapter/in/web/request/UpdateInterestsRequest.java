package com.pickong.user.adapter.in.web.request;

import java.util.List;

/**
 * PUT /me/interests 요청 본문 (#595): {@code {"interests":["CAFE_TOUR","QUIET_COZY"]}}
 * 개수 · 코드 검증은 user 도메인(InterestSelection)이 함. 빠지거나 null이면 빈 목록으로 봐서 장소 취향 최소 개수에서 400
 */
public record UpdateInterestsRequest(List<String> interests) {
}
