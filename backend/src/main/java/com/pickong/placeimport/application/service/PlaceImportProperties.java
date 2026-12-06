package com.pickong.placeimport.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 링크 가져오기 제한 · 보관 설정 (pickong.place-import.*). 비용 폭주를 막는 값들입니다(blueprint 5.3.3).
 *
 * @param maxRunningPerUser 회원당 동시에 진행할 수 있는 작업 수 (기본 2)
 * @param dailyLimitPerUser 회원당 하루(한국 시간 0시 기준) 요청 수. 결과를 재사용한 요청은 세지 않음 (기본 30)
 * @param maxTextLength     붙여넣는 텍스트 최대 글자 수 (기본 20,000)
 * @param maxContentLength  LLM에 넘기는 본문 최대 글자 수. 넘으면 앞에서부터 자름 (기본 20,000)
 * @param cacheTtl          같은 링크의 결과를 재사용하는 기간 (기본 24시간)
 * @param staleAfter        진행 중인데 이만큼 바뀌지 않은 작업은 실패로 정리 (기본 3분)
 * @param retention         끝난 작업 보관 기간. 지나면 지움 (기본 30일)
 * @param retryBackoff      재시도 전 대기 시간 (기본 2초)
 */
@ConfigurationProperties("pickong.place-import")
public record PlaceImportProperties(
        Integer maxRunningPerUser,
        Integer dailyLimitPerUser,
        Integer maxTextLength,
        Integer maxContentLength,
        Duration cacheTtl,
        Duration staleAfter,
        Duration retention,
        Duration retryBackoff) {

    public PlaceImportProperties {
        maxRunningPerUser = positiveOr(maxRunningPerUser, 2);
        dailyLimitPerUser = positiveOr(dailyLimitPerUser, 30);
        maxTextLength = positiveOr(maxTextLength, 20_000);
        maxContentLength = positiveOr(maxContentLength, 20_000);
        cacheTtl = cacheTtl == null ? Duration.ofHours(24) : cacheTtl;
        staleAfter = staleAfter == null ? Duration.ofMinutes(3) : staleAfter;
        retention = retention == null ? Duration.ofDays(30) : retention;
        retryBackoff = retryBackoff == null ? Duration.ofSeconds(2) : retryBackoff;
    }

    private static int positiveOr(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }
}
