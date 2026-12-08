package com.pickong.monitoring.application.port.in;

import com.pickong.monitoring.application.dto.ApiUsageView;
import com.pickong.monitoring.application.dto.ApiUsageView.ApiItem;

public interface ApiUsageUseCase {

    ApiUsageView list(long adminId);

    ApiItem updateLimit(long adminId, String apiId, Integer monthlyLimit, boolean blockOnLimit);
}
