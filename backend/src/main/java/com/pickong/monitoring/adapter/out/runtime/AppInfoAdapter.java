package com.pickong.monitoring.adapter.out.runtime;

import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.dto.SystemStatus.AppEnvironment;
import com.pickong.monitoring.application.port.out.AppInfoPort;
import com.pickong.payment.application.dto.PaymentMode;
import com.pickong.payment.application.port.in.PaymentModeUseCase;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class AppInfoAdapter implements AppInfoPort {

    private final Environment environment;
    private final PaymentModeUseCase paymentMode;
    private final String version;
    private final String commit;
    private final String builtAtRaw;

    public AppInfoAdapter(Environment environment, PaymentModeUseCase paymentMode,
            @Value("${pickong.build.version:0.0.1-SNAPSHOT}") String version,
            @Value("${pickong.build.commit:unknown}") String commit,
            @Value("${pickong.build.time:}") String builtAtRaw) {
        this.environment = environment;
        this.paymentMode = paymentMode;
        this.version = version;
        this.commit = commit;
        this.builtAtRaw = builtAtRaw;
    }

    @Override
    public SystemStatus.App current() {
        String version = this.version == null || this.version.isBlank() ? "0.0.1-SNAPSHOT" : this.version.strip();
        String commit = this.commit == null || this.commit.isBlank() ? "unknown" : this.commit.strip();
        Instant start = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        return new SystemStatus.App(environmentOf(environment.getActiveProfiles()), version, commit,
                builtAt(builtAtRaw, start), paymentMode.current());
    }

    /** prod 가 있으면 DEV 보다 우선. 운영 프로필 이름은 TossKeyPolicy 와 같음 */
    static AppEnvironment environmentOf(String[] profiles) {
        boolean dev = false;
        if (profiles != null) {
            for (String profile : profiles) {
                if ("prod".equals(profile)) {
                    return AppEnvironment.PROD;
                }
                if ("dev".equals(profile)) {
                    dev = true;
                }
            }
        }
        return dev ? AppEnvironment.DEV : AppEnvironment.LOCAL;
    }

    /** 비었거나 형식이 아니면 프로세스 시작 시각 */
    static Instant builtAt(String raw, Instant processStart) {
        if (raw != null && !raw.isBlank()) {
            try {
                return Instant.parse(raw.strip());
            } catch (DateTimeParseException ignored) {
                // 형식이 아니면 프로세스 시작 시각
            }
        }
        return processStart;
    }
}
