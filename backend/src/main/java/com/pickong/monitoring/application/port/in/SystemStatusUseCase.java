package com.pickong.monitoring.application.port.in;

import com.pickong.monitoring.application.dto.SystemStatus;

public interface SystemStatusUseCase {

    SystemStatus getStatus();

    /** 상태를 확인해 장애나 복구로 바뀐 항목만 알림. 알림 설정이 없으면 아무것도 안 함 */
    void checkAndAlert();
}
