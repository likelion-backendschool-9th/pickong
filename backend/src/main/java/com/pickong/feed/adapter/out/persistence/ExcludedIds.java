package com.pickong.feed.adapter.out.persistence;

import java.util.Collection;
import java.util.List;

/**
 * JPQL의 NOT IN에 넘길 id 목록 도우미
 * 빈 목록을 NOT IN ()으로 넘기면 SQL 문법 오류이거나 DB마다 결과가 달라서, 비었으면 어떤 행에도 없는 id 하나를 대신 넣음
 */
final class ExcludedIds {

    // id는 1부터 늘어나는 IDENTITY라 0은 어떤 회원과도 같지 않음
    private static final List<Long> NONE = List.of(0L);

    private ExcludedIds() {
    }

    static Collection<Long> orNone(Collection<Long> ids) {
        return ids == null || ids.isEmpty() ? NONE : ids;
    }
}
