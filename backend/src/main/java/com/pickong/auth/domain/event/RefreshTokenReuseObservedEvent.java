package com.pickong.auth.domain.event;

import java.time.Instant;

/**
 * 폐기된 Refresh Token이 다시 왔습니다(#540). 재발급 트랜잭션이 커밋된 뒤 monitoring이 받아 일별로 셉니다.
 * 세션을 폐기하는 경우도 401을 던지지만 커밋되므로(noRollbackFor) 이벤트가 나갑니다.
 * <p>
 * 회원 id · family · 토큰 원문 · 해시는 넣지 않습니다. 통계에 필요 없고, 탈퇴 정리 대상이 늘지 않게 하기 위해서입니다.
 *
 * @param outcome             유예로 재발급했는지, 세션을 폐기했는지
 * @param reason              왜 그렇게 됐는지
 * @param sinceRevokedSeconds 다시 온 토큰이 폐기된 뒤 지난 초. 동시에 온 요청이라 아직 폐기 전에 읽었으면 0
 * @param occurredAt          발생 시각
 */
public record RefreshTokenReuseObservedEvent(Outcome outcome, Reason reason, long sinceRevokedSeconds, Instant occurredAt) {

    public enum Outcome {
        /** 재발급 응답을 못 받은 재시도로 보고 세션을 유지한 채 새로 발급 */
        GRACE_RETRY,
        /** 재사용(탈취 의심)으로 보고 세션(family) 전체를 폐기 */
        REVOKED
    }

    public enum Reason {
        /** 유예 시간(30초) 안에 옛 토큰이 다시 옴 (GRACE_RETRY) */
        WITHIN_GRACE,
        /** 유예 시간이 지난 뒤 옛 토큰이 다시 옴 (REVOKED) */
        GRACE_EXPIRED,
        /** 유예 안이지만 family에 살아 있는 토큰이 없음: 로그아웃 · 제재 · 이미 재사용 감지로 끝난 세션 (REVOKED) */
        SESSION_ENDED,
        /** 같은 토큰으로 동시에 온 요청. 앞 요청이 먼저 바꿔 재시도로 처리했거나(GRACE_RETRY), 그 사이 또 바뀌어 실패함(REVOKED) */
        CONCURRENT
    }
}
