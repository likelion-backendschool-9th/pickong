package com.pickong.monitoring.adapter.in.web;

import com.pickong.monitoring.application.port.in.TrafficRecordUseCase;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 슬라이스 테스트는 이 설정을 올리지 않음. 전체 애플리케이션에서만 요청 집계 필터를 등록 */
@Configuration
class RequestTrafficConfig {

    @Bean
    RequestTrafficFilter requestTrafficFilter(TrafficRecordUseCase traffic, Clock clock) {
        return new RequestTrafficFilter(traffic, clock);
    }
}
