package com.pickong.user.application.port.in;

import com.pickong.user.application.dto.UserProfile;
import java.util.List;

/**
 * 사용자 검색 (common 5.20 통합 검색 {@code type=user}, #367).
 * 홈 검색에서 {@code @}를 붙여 찾을 때와 DM 대화 상대를 찾을 때 씁니다.
 */
public interface UserSearchUseCase {

    /** 한 번에 돌려주는 최대 회원 수. 페이지는 없습니다. */
    int MAX_RESULTS = 50;

    /**
     * 아이디({@code username})로만 찾습니다. 이름 · 닉네임은 찾지 않습니다.
     * 대소문자를 무시하고, 완전 일치 &gt; 앞부분 일치 &gt; 포함 순이며 같으면 아이디 오름차순입니다.
     * 프로필과 같은 기준으로 정상(ACTIVE) 회원만, 차단 사이(양방향)는 빼고 돌려줍니다.
     *
     * @param viewerId 보는 회원 (로그인 필수)
     * @param query    검색어. 앞뒤 공백과 맨 앞의 {@code @} 하나를 빼고, 비면 빈 목록
     */
    List<UserProfile> search(long viewerId, String query);
}
