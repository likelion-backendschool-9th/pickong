package com.pickong.placeimport.adapter.out.external.geocode;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 행정안전부 도로명주소 API 설정 (pickong.place-import.juso.*). 승인키는 환경변수로만 넣습니다.
 * 두 API는 승인키가 따로입니다. 하나라도 없으면 좌표 변환만 건너뛰고(후보는 지도에서 직접 지정) 앱은 그대로 동작합니다.
 *
 * @param searchKey     도로명주소 검색 API 승인키 (JUSO_SEARCH_API_KEY)
 * @param coordKey      좌표제공 검색 API 승인키 (JUSO_COORD_API_KEY)
 * @param baseUrl       API 주소 (기본 https://business.juso.go.kr)
 * @param timeout       호출마다 응답 시간 제한 (기본 5초)
 * @param coordInterval 좌표제공 API 호출 사이 최소 간격. 5초에 10번 넘게 부르지 않게 (기본 500ms)
 */
@ConfigurationProperties("pickong.place-import.juso")
public record JusoProperties(String searchKey, String coordKey, String baseUrl, Duration timeout, Duration coordInterval) {

    public JusoProperties {
        searchKey = searchKey == null ? "" : searchKey.strip();
        coordKey = coordKey == null ? "" : coordKey.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://business.juso.go.kr" : baseUrl.strip();
        timeout = timeout == null ? Duration.ofSeconds(5) : timeout;
        coordInterval = coordInterval == null ? Duration.ofMillis(500) : coordInterval;
    }

    public boolean hasKeys() {
        return !searchKey.isEmpty() && !coordKey.isEmpty();
    }
}
