package com.pickong.notification.adapter.in.scheduler;

import com.pickong.common.scheduling.JobName;
import com.pickong.notification.application.port.in.DeviceUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 오래 쓰지 않은 푸시 기기를 매일 지웁니다 (#383). 로그인이 저절로 풀린 브라우저는 로그아웃 때의 등록 해제를 거치지 않아,
 * 그대로 두면 이전 계정의 푸시가 계속 갑니다. 기준은 {@code pickong.push.device.stale-after}, 시각은 {@code cleanup-cron}(한국 시간)입니다.
 */
@Component
public class StaleDeviceCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(StaleDeviceCleanupScheduler.class);

    private final DeviceUseCase deviceUseCase;

    public StaleDeviceCleanupScheduler(DeviceUseCase deviceUseCase) {
        this.deviceUseCase = deviceUseCase;
    }

    /** 기본 매일 04:20(한국 시간). 실패해도 다음 날 다시 돌기 때문에 여기서 재시도하지 않습니다. */
    @JobName("오래 쓰지 않은 기기 정리")
    @Scheduled(cron = "${pickong.push.device.cleanup-cron}", zone = "Asia/Seoul")
    public void run() {
        int deleted = deviceUseCase.deleteStale();
        log.info("오래 쓰지 않은 푸시 기기 정리: {}건 삭제", deleted);
    }
}
