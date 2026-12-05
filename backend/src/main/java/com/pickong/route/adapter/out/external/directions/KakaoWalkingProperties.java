package com.pickong.route.adapter.out.external.directions;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 카카오맵 도보 경로 조회 설정 (pickong.route.kakao.*). REST API 키는 환경변수로만 넣습니다(KAKAO_REST_API_KEY).
 * 키가 없으면 부르지 않고 직선거리 어림값만 씁니다. 카카오디벨로퍼스 앱 관리 > 카카오맵 > 사용 설정이 켜져 있어야 합니다.
 *
 * @param restApiKey REST API 키 (카카오 로그인과 같은 앱이면 KAKAO_CLIENT_ID와 같은 값)
 * @param baseUrl    API 주소 (기본 https://dapi.kakao.com)
 * @param timeout    호출마다 응답 시간 제한 (기본 3초)
 */
@ConfigurationProperties("pickong.route.kakao")
public record KakaoWalkingProperties(String restApiKey, String baseUrl, Duration timeout) {

    public KakaoWalkingProperties {
        restApiKey = restApiKey == null ? "" : restApiKey.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://dapi.kakao.com" : baseUrl.strip();
        timeout = timeout == null ? Duration.ofSeconds(3) : timeout;
    }

    public boolean hasKey() {
        return !restApiKey.isEmpty();
    }
}
