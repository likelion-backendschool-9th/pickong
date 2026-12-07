package com.pickong.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {

    private static MockHttpServletRequest request(String remote, String forwarded) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remote);
        if (forwarded != null) {
            request.addHeader("X-Forwarded-For", forwarded);
        }
        return request;
    }

    @Test
    @DisplayName("내부 프록시를 거치면 X-Forwarded-For의 오른쪽부터 처음 나오는 공인 주소를 쓴다")
    void usesRightmostPublicHop() {
        assertThat(ClientIp.of(request("172.18.0.5", "203.0.113.7, 172.18.0.1"))).isEqualTo("203.0.113.7");
        // 사용자가 앞에 넣은 가짜 값은 쓰지 않는다
        assertThat(ClientIp.of(request("172.18.0.5", "8.8.8.8, 203.0.113.7, 10.0.0.2"))).isEqualTo("203.0.113.7");
        assertThat(ClientIp.of(request("172.18.0.5", "10.0.0.9, 203.0.113.7, 172.18.0.1"))).isEqualTo("203.0.113.7");
    }

    @Test
    @DisplayName("상대가 공인 주소면 헤더를 믿지 않고, 모두 내부 주소면 가장 왼쪽을 쓴다")
    void trustsOnlyInternalProxies() {
        assertThat(ClientIp.of(request("198.51.100.4", "1.2.3.4"))).isEqualTo("198.51.100.4");
        assertThat(ClientIp.of(request("127.0.0.1", "192.168.0.10, 127.0.0.1"))).isEqualTo("192.168.0.10");
        assertThat(ClientIp.of(request("127.0.0.1", null))).isEqualTo("127.0.0.1");
    }

    @Test
    @DisplayName("형식이 틀린 값을 만나면 그보다 왼쪽은 믿지 않는다")
    void stopsAtGarbage() {
        assertThat(ClientIp.of(request("172.18.0.5", "203.0.113.7, unknown, 172.18.0.1"))).isEqualTo("172.18.0.1");
    }

    @Test
    @DisplayName("IP는 문자 그대로만 받고 IPv6는 표준 표기로 바꾼다")
    void normalizes() {
        assertThat(ClientIp.normalize(" 203.0.113.7 ")).contains("203.0.113.7");
        assertThat(ClientIp.normalize("2001:DB8::1")).contains("2001:db8:0:0:0:0:0:1");
        assertThat(ClientIp.normalize("256.1.1.1")).isEmpty();
        assertThat(ClientIp.normalize("example.com")).isEmpty();
        assertThat(ClientIp.normalize("10.0.0.0/8")).isEmpty();
    }
}
