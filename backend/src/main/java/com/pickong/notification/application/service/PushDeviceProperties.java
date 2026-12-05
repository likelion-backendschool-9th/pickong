package com.pickong.notification.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 푸시 기기 설정 (pickong.push.device.*).
 *
 * @param staleAfter 마지막 사용이 이만큼 지난 기기를 정리 작업이 지웁니다(기본 15일). 로그인 유지 기간(refresh-token.ttl)보다 길어야
 *                   아직 로그인된 기기를 지우지 않습니다
 */
@ConfigurationProperties("pickong.push.device")
public record PushDeviceProperties(Duration staleAfter) {

    public PushDeviceProperties {
        if (staleAfter == null) {
            staleAfter = Duration.ofDays(15);
        }
    }
}
