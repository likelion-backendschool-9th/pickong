package com.pickong.feed.application.port.out;

import java.util.Collection;
import java.util.Set;

/**
 * 게시물 작성자가 활동 중(ACTIVE)인지 (#103). users(user) 테이블을 읽음.
 * 작성자가 탈퇴 유예 · 탈퇴 · 정지 · 영구 정지면 그 게시물을 남에게 숨깁니다 (blueprint '회원 탈퇴 결정', 작성자 상태로 숨김).
 * 게시물 데이터를 바꾸지 않으므로 탈퇴를 취소하거나 정지가 풀리면 바로 다시 보입니다.
 * 구현: feed.adapter.out.persistence.query.FeedAuthorStatusQueryAdapter (blueprint 6.1 조회 예외)
 */
public interface FeedAuthorStatusQueryPort {

    /** userIds 중 활동 중이 아닌 회원 id. 없는 회원은 담지 않음. 빈 목록은 조회하지 않고 빈 집합 */
    Set<Long> inactiveAmong(Collection<Long> userIds);

    /**
     * 추천 탭에서 글을 뺄 회원 id: 활동 중이 아닌 회원.
     * 익명화가 끝난 회원(WITHDRAWN)은 지우지 않은 게시물이 있을 때만 담아 목록이 계속 커지지 않게 합니다 (#103).
     */
    Set<Long> hiddenAuthorIds();
}
