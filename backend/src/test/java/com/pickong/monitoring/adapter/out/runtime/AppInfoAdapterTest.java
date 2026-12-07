package com.pickong.monitoring.adapter.out.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.monitoring.application.dto.SystemStatus.AppEnvironment;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppInfoAdapterTest {

    @Test
    @DisplayName("prod가 있으면 개발 프로필보다 운영이다")
    void prodWins() {
        assertThat(AppInfoAdapter.environmentOf(new String[] {"dev", "prod"})).isEqualTo(AppEnvironment.PROD);
        assertThat(AppInfoAdapter.environmentOf(new String[] {"dev"})).isEqualTo(AppEnvironment.DEV);
        assertThat(AppInfoAdapter.environmentOf(new String[] {})).isEqualTo(AppEnvironment.LOCAL);
    }

    @Test
    @DisplayName("배포 시각이 없거나 형식이 아니면 프로세스 시작 시각을 쓴다")
    void fallsBackWhenTheBuildTimeIsMissing() {
        Instant start = Instant.parse("2026-12-07T03:00:00Z");
        assertThat(AppInfoAdapter.builtAt(null, start)).isEqualTo(start);
        assertThat(AppInfoAdapter.builtAt("  ", start)).isEqualTo(start);
        assertThat(AppInfoAdapter.builtAt("어제", start)).isEqualTo(start);
        assertThat(AppInfoAdapter.builtAt("2026-12-01T00:00:00Z", start)).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    }
}
