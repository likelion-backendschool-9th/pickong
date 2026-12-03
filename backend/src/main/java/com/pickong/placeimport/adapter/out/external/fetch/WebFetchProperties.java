package com.pickong.placeimport.adapter.out.external.fetch;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 링크 본문 수집 설정 (pickong.place-import.fetch.*).
 *
 * @param connectTimeout 연결 시간 제한 (기본 5초)
 * @param readTimeout    응답 헤더를 받을 때까지의 시간 제한. 이동(redirect)마다 따로 셈 (기본 10초)
 * @param maxBytes       받을 최대 크기. 넘으면 웹페이지가 아닌 것으로 봄 (기본 3MB)
 * @param maxRedirects   따라갈 최대 이동 수 (기본 5)
 * @param userAgent      요청에 붙이는 User-Agent
 * @param totalTimeout   수집 한 번 전체(이동 · 본문 받기 포함)의 마감 시간 (기본 20초). 헤더만 보내고 본문을 아주 느리게
 *                       보내는 서버가 실행 스레드를 붙잡지 못하게 합니다
 */
@ConfigurationProperties("pickong.place-import.fetch")
public record WebFetchProperties(
        Duration connectTimeout,
        Duration readTimeout,
        Long maxBytes,
        Integer maxRedirects,
        String userAgent,
        Duration totalTimeout) {

    public WebFetchProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(10) : readTimeout;
        maxBytes = maxBytes == null || maxBytes <= 0 ? 3L * 1024 * 1024 : maxBytes;
        maxRedirects = maxRedirects == null || maxRedirects < 0 ? 5 : maxRedirects;
        userAgent = userAgent == null || userAgent.isBlank()
                ? "Mozilla/5.0 (compatible; PickongBot/1.0)"
                : userAgent;
        totalTimeout = totalTimeout == null ? Duration.ofSeconds(20) : totalTimeout;
    }
}
