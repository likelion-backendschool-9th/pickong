package com.pickong.monitoring.adapter.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.scheduling.JobName;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

class JobNamesTest {

    @Test
    @DisplayName("이름이 있으면 그 이름을, 없으면 클래스와 메서드를 쓴다")
    void readsTheAnnotation() throws Exception {
        ScheduledMethodRunnable named = new ScheduledMethodRunnable(new Sample(), "named");
        assertThat(JobNames.of(named)).isEqualTo("결제 승인 복구");
        assertThat(JobNames.of(new ScheduledMethodRunnable(new Sample(), "plain"))).isEqualTo("Sample.plain");
        assertThat(JobNames.of(new Wrapped(named))).isEqualTo("결제 승인 복구");
        assertThat(JobNames.of(() -> { })).isNull();
    }

    /** 스프링이 예약 작업을 감쌀 때와 같이 안의 runnable 필드를 둠 */
    private static final class Wrapped implements Runnable {
        private final Runnable runnable;

        private Wrapped(Runnable runnable) {
            this.runnable = runnable;
        }

        @Override
        public void run() {
            runnable.run();
        }
    }

    static class Sample {
        @JobName("결제 승인 복구")
        public void named() {
        }

        public void plain() {
        }
    }
}
