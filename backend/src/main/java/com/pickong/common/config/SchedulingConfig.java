package com.pickong.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 예약 작업(@Scheduled)을 켭니다. 작업은 각 모듈의 {@code adapter/in/scheduler}에만 두고, in-port만 호출합니다.
 * <p>
 * 스레드 수는 {@code spring.task.scheduling.pool.size}(환경변수 SCHEDULING_POOL_SIZE, 기본 4)입니다. 오래 걸리는 작업이 다른 작업을 막지 않게 하려는 값이고,
 * 한 작업이 길어져도 나머지가 계속 돌도록 작업이 늘면 함께 늘립니다.
 * <p>
 * 지금은 서버가 한 대라 분산 잠금(ShedLock 등)을 쓰지 않습니다. 여러 대로 늘릴 때, 여러 번 실행되면 안 되는 작업이 생기면 그때 추가합니다.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
