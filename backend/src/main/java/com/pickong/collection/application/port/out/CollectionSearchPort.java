package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionSearchItem;
import java.util.List;

/**
 * 컬렉션 검색 쿼리. 지금은 PostgreSQL({@code pg_trgm} · 자모 분해)이고, 검색엔진으로 바꿀 때는 이 포트의 어댑터만 바꿉니다.
 * 팔로우 · 차단(social) · 회원(user) 테이블을 함께 읽으므로 구현은 조회 어댑터(query/)에 둡니다 (blueprint 6.1).
 */
public interface CollectionSearchPort {

    /**
     * @param viewerId 보는 회원
     * @param query    앞뒤 공백을 뺀 검색어. 비어 있지 않음
     * @param limit    최대 개수 (1 이상)
     */
    List<CollectionSearchItem> search(long viewerId, String query, int limit);
}
