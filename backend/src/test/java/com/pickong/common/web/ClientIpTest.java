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
    @DisplayName("Tomcat이 제공한 주소를 사용하고 요청 헤더는 다시 해석하지 않는다")
    void usesServletRemoteAddress() {
        assertThat(ClientIp.of(request("198.51.100.4", "203.0.113.7"))).isEqualTo("198.51.100.4");
        assertThat(ClientIp.of(request("172.18.0.5", "203.0.113.7"))).isEqualTo("172.18.0.5");
        assertThat(ClientIp.of(request("127.0.0.1", "192.168.0.10"))).isEqualTo("127.0.0.1");
        assertThat(ClientIp.of(request("2001:DB8::1", null))).isEqualTo("2001:db8:0:0:0:0:0:1");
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
