package com.pickong.monitoring.application.port.out;

import com.pickong.monitoring.application.dto.SystemStatus;

public interface AppInfoPort {

    SystemStatus.App current();
}
