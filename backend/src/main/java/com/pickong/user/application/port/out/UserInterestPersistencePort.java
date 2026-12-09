package com.pickong.user.application.port.out;

import java.time.OffsetDateTime;
import java.util.Set;

/** 회원 관심사 저장소 (user_interests, #595). 코드 문자열만 주고받음 */
public interface UserInterestPersistencePort {

    Set<String> findCodes(Long userId);

    /** 회원 행을 잠근 뒤 기존 관심사를 지우고 새로 넣음. 같은 회원의 동시 수정이 겹쳐도 UNIQUE 위반이 나지 않음 */
    void replace(Long userId, Set<String> codes, OffsetDateTime now);

    /** 탈퇴 익명화 때 관심사를 모두 지움 */
    void deleteAll(Long userId);
}
