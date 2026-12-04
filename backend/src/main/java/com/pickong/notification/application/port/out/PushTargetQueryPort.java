package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.PushTarget;
import java.util.Collection;
import java.util.List;

/** 푸시를 보낼 기기 찾기 */
public interface PushTargetQueryPort {

    /** 이 회원들 중 정상(ACTIVE) 회원의, 기기별 푸시가 켜진 기기 */
    List<PushTarget> findTargets(Collection<Long> userIds);
}
