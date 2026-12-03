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
     * 활동 중이 아닌 모든 회원 id (추천 탭에서 글을 뺄 때).
     * 익명화 때 게시물을 소프트 삭제하는 작업(#103)이 들어오면 익명화가 끝난 회원(WITHDRAWN)은 빼서 목록이 계속 커지지 않게 합니다.
     */
    Set<Long> hiddenAuthorIds();
}
