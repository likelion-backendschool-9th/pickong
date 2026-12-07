package com.pickong.placeimport.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.placeimport.application.port.in.ImportJobExecutionUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 가져오기 작업 정리.
 * <ul>
 *   <li>1분마다: 오래 멈춘 진행 중 작업(서버 재시작 · 실행 대기열 가득 참)을 실패로. 화면 polling이 끝나도록</li>
 *   <li>매일 04:40(한국 시간): 보관 기간이 지난 끝난 작업 삭제 (pickong.place-import.cleanup-cron)</li>
 * </ul>
 * 오래 멈춘 작업은 다시 실행하지 않습니다. 사용자가 이미 화면을 떠났을 수 있고, LLM 비용이 다시 들기 때문입니다.
 */
@Component
public class ImportJobMaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(ImportJobMaintenanceScheduler.class);

    private final ImportJobExecutionUseCase jobs;

    public ImportJobMaintenanceScheduler(ImportJobExecutionUseCase jobs) {
        this.jobs = jobs;
    }

    @JobName("멈춘 가져오기 정리")
    @Scheduled(fixedDelayString = "${pickong.place-import.stale-check-interval-ms:60000}",
            initialDelayString = "${pickong.place-import.stale-check-interval-ms:60000}")
    public void failStaleJobs() {
        int failed = jobs.failStaleJobs();
        if (failed > 0) {
            log.warn("오래 멈춘 가져오기 작업 {}건을 실패로 정리", failed);
        }
    }

    @JobName("지난 가져오기 삭제")
    @Scheduled(cron = "${pickong.place-import.cleanup-cron:0 40 4 * * *}", zone = "Asia/Seoul")
    public void deleteExpiredJobs() {
        log.info("보관 기간이 지난 가져오기 작업 {}건 삭제", jobs.deleteExpiredJobs());
    }
}
