package com.pickong.placeimport.adapter.out.external.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.domain.vo.ImportFailure;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 연결 전 주소 확인(SSRF 차단). 실제로 연결하지 않도록 DNS 조회를 바꿔 넣습니다. */
class SafeHttpClientTest {

    private static final WebFetchProperties PROPERTIES = new WebFetchProperties(null, null, null, null, null);

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.0.10", "169.254.169.254", "100.64.0.1",
            "0.0.0.0", "224.0.0.1", "255.255.255.255", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1",
            "::ffff:169.254.169.254"})
    @DisplayName("루프백 · 사설망 · 메타데이터 · 예약 대역 · IPv6 로컬로 풀리는 호스트는 막음")
    void blockedAddresses(String ip) throws UnknownHostException {
        assertThat(BlockedAddresses.isBlocked(InetAddress.getByName(ip))).isTrue();
        assertBlocked(clientResolving(ip), "https://evil.example.com/");
    }

    @Test
    @DisplayName("공인 주소는 통과, 여러 IP 중 하나라도 내부 주소면 막음")
    void publicAddress() throws UnknownHostException {
        SafeHttpClient client = clientResolving("203.0.113.10");
        assertThatCode(() -> client.checkAllowed(URI.create("https://blog.example.com/post/1"))).doesNotThrowAnyException();

        InetAddress[] mixed = {InetAddress.getByName("203.0.113.10"), InetAddress.getByName("10.0.0.1")};
        assertBlocked(new SafeHttpClient(PROPERTIES, host -> mixed), "https://blog.example.com/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///etc/passwd", "ftp://example.com/", "https://example.com:8080/",
            "http://example.com:22/", "https://user@example.com/"})
    @DisplayName("http(s) · 기본 포트가 아니거나 계정 정보가 있으면 막음")
    void blockedUris(String uri) throws UnknownHostException {
        assertBlocked(clientResolving("203.0.113.10"), uri);
    }

    @Test
    @DisplayName("호스트를 찾을 수 없으면 열 수 없음(재시도 가능)")
    void unknownHost() {
        SafeHttpClient client = new SafeHttpClient(PROPERTIES, host -> {
            throw new UnknownHostException(host);
        });
        assertThatThrownBy(() -> client.checkAllowed(URI.create("https://nowhere.example/")))
                .isInstanceOfSatisfying(ImportStepException.class,
                        e -> assertThat(e.failure()).isEqualTo(ImportFailure.SOURCE_UNREACHABLE));
    }

    private static SafeHttpClient clientResolving(String ip) throws UnknownHostException {
        InetAddress[] addresses = {InetAddress.getByName(ip)};
        return new SafeHttpClient(PROPERTIES, host -> addresses);
    }

    private static void assertBlocked(SafeHttpClient client, String uri) {
        assertThatThrownBy(() -> client.checkAllowed(URI.create(uri)))
                .isInstanceOfSatisfying(ImportStepException.class,
                        e -> assertThat(e.failure()).isEqualTo(ImportFailure.SOURCE_BLOCKED));
    }
}
