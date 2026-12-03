package com.pickong.placeimport.adapter.in.event;

import com.pickong.placeimport.application.port.in.ImportJobExecutionUseCase;
import com.pickong.placeimport.domain.event.ImportJobRequestedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 작업 저장이 커밋되면 실행 스레드에 넘깁니다(blueprint 6.3: 커밋 후 이벤트 + 비동기 + DB 상태 기반 복구).
 * 커밋 전에 실행하면 실행 스레드가 아직 저장되지 않은 작업을 읽지 못하므로 AFTER_COMMIT입니다.
 * <p>실행 스레드는 이 리스너만 씁니다. Executor 빈으로 등록하면 Spring Boot 기본 실행기 자동 설정이 꺼지므로 빈으로 두지 않습니다.
 * 대기열이 가득 차면 실행하지 않고, 그 작업은 오래 멈춘 작업 정리(ImportJobMaintenanceScheduler)가 실패로 바꿉니다.
 */
@Component
class ImportJobRequestedListener implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ImportJobRequestedListener.class);

    private final ImportJobExecutionUseCase execution;
    private final ThreadPoolTaskExecutor executor;

    ImportJobRequestedListener(ImportJobExecutionUseCase execution) {
        this.execution = execution;
        this.executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("place-import-");
        // ThreadPoolTaskExecutor는 대기열이 가득 차야 core를 넘어 스레드를 늘리므로, 실제로 일하는 스레드 수는 core입니다.
        // 한 회원의 동시 실행 한도(2)를 다 써도 다른 회원 작업이 돌 수 있게 4개로 둡니다. 한 작업은 수집 마감 시간(totalTimeout)과
        // LLM 호출 시간 제한 안에서 끝나므로 스레드가 계속 묶이지 않습니다.
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        // 종료할 때 진행 중인 작업을 기다리지 않습니다. 멈춘 작업은 다음 실행에서 정리됩니다.
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(ImportJobRequestedEvent event) {
        try {
            executor.execute(() -> execution.run(event.jobId()));
        } catch (TaskRejectedException e) {
            // 요청은 이미 성공으로 응답했으므로 여기서 실패시키지 않습니다.
            log.warn("가져오기 {}: 실행 대기열이 가득 차 시작하지 못함", event.jobId());
        }
    }

    @Override
    public void destroy() {
        executor.shutdown();
    }
}
