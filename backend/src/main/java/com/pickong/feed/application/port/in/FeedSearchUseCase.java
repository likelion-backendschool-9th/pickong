package com.pickong.feed.application.port.in;

import com.pickong.feed.domain.model.Feed;
import java.util.List;

/**
 * 게시물 검색 (common 5.20 통합 검색 {@code type=post}, #369). 홈 검색의 게시물 탭에서 씁니다.
 * 의미검색(#373)이 붙기 전까지는 이 키워드 검색이 게시물 검색 전부입니다.
 */
public interface FeedSearchUseCase {

    /** 한 번에 돌려주는 최대 게시물 수. 페이지는 없습니다. */
    int MAX_RESULTS = 50;

    /**
     * 본문(나눠 쓴 텍스트 항목 · 사진 한마디 포함)이나 게시물에 올라간 장소 이름에 검색어가 들어 있는 게시물을 최신순으로 찾습니다.
     * 작성자 이름으로는 찾지 않습니다. 대소문자는 무시하고, 장소 이름은 띄어쓰기도 무시합니다.
     * 보이는 조건은 피드 목록과 같습니다: 내 글 전부, 남의 전체 공개, 팔로우한 사람의 팔로워 공개.
     * 차단 사이(양방향) · 활동 중이 아닌 작성자 · 삭제 · 관리자 숨김은 뺍니다.
     *
     * @param viewerId 보는 회원 (로그인 필수)
     * @param query    검색어. 앞뒤 공백을 빼고, 비면 빈 목록
     * @return 최신순(작성 시각, 공개 id 내림차순). 응답 모양은 부르는 쪽이 FeedViewUseCase로 만듭니다(피드 목록과 같음)
     */
    List<Feed> search(long viewerId, String query);
}
