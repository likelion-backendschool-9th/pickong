package com.pickong.placeimport.adapter.out.external.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.domain.vo.ImportFailure;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 연결 전 주소 확인(SSRF 차단). 실제로 연결하지 않도록 DNS 조회를 바꿔 넣습니다. */
class SafeHttpClientTest {

    private static final WebFetchProperties PROPERTIES = new WebFetchProperties(null, null, null, null, null, null);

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

    // ── 시간 · 크기 제한 (로컬 서버로 실제 연결) ─────────────────────────────

    @Test
    @DisplayName("헤더만 보내고 본문을 1초에 1바이트씩 보내는 서버는 수집 마감 시간에 끊고 스레드를 돌려줌")
    void slowBodyStopsAtDeadline() throws IOException {
        HttpServer server = server(exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                for (int i = 0; i < 60; i++) {
                    body.write('a');
                    body.flush();
                    Thread.sleep(1000);
                }
            } catch (InterruptedException | IOException ignored) {
                // 클라이언트가 끊으면 여기로 옴
            }
        });
        try {
            SafeHttpClient client = localClient(new WebFetchProperties(null, Duration.ofSeconds(1), null, null, null, Duration.ofSeconds(2)));
            long started = System.nanoTime();
            assertThatThrownBy(() -> client.get(url(server)))
                    .isInstanceOfSatisfying(ImportStepException.class,
                            e -> assertThat(e.failure()).isEqualTo(ImportFailure.SOURCE_UNREACHABLE));
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("본문이 최대 크기를 넘으면 받기를 멈추고 웹페이지가 아닌 것으로 봄, 크기 안이면 그대로 받음")
    void sizeLimit() throws IOException {
        byte[] page = "<html>안녕</html>".getBytes(StandardCharsets.UTF_8);
        HttpServer server = server(exchange -> {
            byte[] body = exchange.getRequestURI().getPath().equals("/big") ? new byte[200] : page;
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        try {
            SafeHttpClient client = localClient(new WebFetchProperties(null, null, 100L, null, null, null));
            assertThatThrownBy(() -> client.get(url(server) + "big"))
                    .isInstanceOfSatisfying(ImportStepException.class,
                            e -> assertThat(e.failure()).isEqualTo(ImportFailure.SOURCE_NOT_SUPPORTED));

            SafeHttpClient.Response response = client.get(url(server) + "ok");
            assertThat(response.body()).isEqualTo(page);
            assertThat(response.charset()).isEqualTo(StandardCharsets.UTF_8);
        } finally {
            server.stop(0);
        }
    }

    private static HttpServer server(com.sun.net.httpserver.HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", handler);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        return server;
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    /** 로컬 서버에 붙도록 주소 확인(루프백 · 포트 차단)만 건너뜀. 시간 · 크기 제한은 실제 코드 그대로 */
    private static SafeHttpClient localClient(WebFetchProperties properties) {
        return new SafeHttpClient(properties, InetAddress::getAllByName) {
            @Override
            void checkAllowed(URI uri) {
            }
        };
    }
}
