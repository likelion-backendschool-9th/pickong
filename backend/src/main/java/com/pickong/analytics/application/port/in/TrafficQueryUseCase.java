package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.InflowReport;
import com.pickong.analytics.application.dto.RetentionReport;

public interface TrafficQueryUseCase {

    /** days는 7, 30, 90. 오늘을 포함한 한국 날짜이고 바로 앞 기간과 비교함 */
    InflowReport inflow(int days);

    /** 기준일은 어제. 이번 주 월요일까지 가입 주 8개 */
    RetentionReport retention();
}
