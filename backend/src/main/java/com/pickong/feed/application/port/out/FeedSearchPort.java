package com.pickong.feed.application.port.out;

import java.util.Collection;
import java.util.List;

/**
 * 게시물 키워드 검색 쿼리. 장소 이름(places, place 모듈 테이블)을 함께 읽으므로 구현은 조회 어댑터(query/)에 둡니다 (blueprint 6.1).
 * 팔로우 · 차단은 이 포트가 읽지 않고, 서비스가 social in-port로 받은 목록을 넘깁니다(피드 목록과 같음).
 * 검색엔진으로 바꿀 때는 이 포트의 어댑터만 바꿉니다.
 * 구현: feed.adapter.out.persistence.query.FeedSearchQueryAdapter
 */
public interface FeedSearchPort {

    /**
     * @param viewerId          보는 회원. 이 회원의 글은 공개 범위와 관계없이 넣습니다
     * @param query             앞뒤 공백을 뺀 검색어. 비어 있지 않음
     * @param excludedAuthorIds 글을 빼는 작성자 (차단 사이 · 활동 중이 아닌 회원). 보는 회원은 들어 있지 않음
     * @param followeeIds       보는 회원이 팔로우하는 작성자 (팔로워 공개 글을 넣을 대상)
     * @param limit             최대 개수 (1 이상)
     * @return 찾은 게시물 id, 최신순
     */
    List<Long> search(long viewerId, String query, Collection<Long> excludedAuthorIds, Collection<Long> followeeIds,
            int limit);
}
