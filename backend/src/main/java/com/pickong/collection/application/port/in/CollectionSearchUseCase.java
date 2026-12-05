package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.CollectionSearchItem;
import java.util.List;

/**
 * 컬렉션 검색 (common 5.20 통합 검색 {@code type=collection}, #368). 홈 검색의 컬렉션 탭에서 씁니다.
 */
public interface CollectionSearchUseCase {

    /** 한 번에 돌려주는 최대 컬렉션 수. 페이지는 없습니다. */
    int MAX_RESULTS = 50;

    /**
     * 제목으로 찾습니다. 완전 일치 &gt; 앞부분 일치 &gt; 포함 &gt; 오타(유사도) 순이고, 같으면 최신순입니다.
     * 띄어쓰기는 무시합니다. 보이는 조건은 프로필 컬렉션 탭과 같습니다(관계에 따른 공개 범위, 차단 사이 · 삭제 ·
     * 관리자 숨김 제외, 소유자 ACTIVE). 여기에 더해 탐색 비노출({@code is_listed = false}) 컬렉션은 본인 것도 뺍니다.
     *
     * @param viewerId 보는 회원 (로그인 필수)
     * @param query    검색어. 앞뒤 공백을 빼고, 비면 빈 목록
     */
    List<CollectionSearchItem> search(long viewerId, String query);
}
