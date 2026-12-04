package com.pickong.user.application.port.out;

import com.pickong.user.application.dto.UserProfile;
import java.util.List;

/**
 * 사용자 검색 쿼리. 지금은 PostgreSQL이고, 검색엔진으로 바꿀 때는 이 포트의 어댑터만 바꿉니다.
 * 차단 · 팔로우(social 모듈 테이블)를 함께 읽으므로 구현은 조회 어댑터(query/)에 둡니다 (blueprint 6.1).
 * 구현: user.adapter.out.persistence.query.UserSearchQueryAdapter
 */
public interface UserSearchPort {

    /**
     * @param viewerId 보는 회원
     * @param query    앞뒤 공백 · 맨 앞 {@code @}를 빼고 소문자로 맞춘 검색어. 비어 있지 않음
     * @param limit    최대 개수 (1 이상)
     */
    List<UserProfile> search(long viewerId, String query, int limit);
}
