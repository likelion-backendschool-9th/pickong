package com.pickong.user.adapter.in.web.response;

import java.util.List;

/** 내 관심사 응답 (#595): {@code {"interests":["CAFE_TOUR","QUIET_COZY"]}}. 목록 순서이고 고른 적 없으면 [] */
public record InterestsResponse(List<String> interests) {
}
