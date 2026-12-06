package com.pickong.placeimport.adapter.out.external.fetch;

import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.domain.vo.ImportFailure;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 사용자가 준 링크를 읽는 HTTP 클라이언트. 서버 안쪽을 들여다보는 데 쓰이지 않도록(SSRF) 연결 전마다 확인합니다.
 * <ul>
 *   <li>http(s)와 기본 포트(80 · 443)만</li>
 *   <li>호스트의 모든 IP가 공인 주소여야 함 ({@link BlockedAddresses})</li>
 *   <li>이동(redirect)은 자동으로 따라가지 않고, 이동할 주소마다 같은 확인을 다시 함 (최대 횟수 있음)</li>
 *   <li>HTML · 텍스트만, 크기 · 시간 제한</li>
 *   <li>수집 한 번 전체(이동 · 본문 받기 포함)에 마감 시간. 헤더만 보내고 본문을 느리게 보내는 서버도 이 시간이 지나면 끊음</li>
 * </ul>
 * 확인한 뒤 실제 연결할 때 DNS를 다시 조회하므로, 그 짧은 사이에 응답을 바꾸는 DNS(리바인딩)는 막지 못합니다.
 * 응답 내용을 사용자에게 그대로 돌려주지 않고(LLM이 뽑은 장소 이름만 돌아감) 내부 주소 차단이 함께 있어 위험이 작다고 봅니다.
 */
@Component
@EnableConfigurationProperties(WebFetchProperties.class)
public class SafeHttpClient {

    /** 받은 응답. uri는 이동을 따라간 뒤 실제로 읽은 주소입니다. charset은 Content-Type에 없으면 null */
    public record Response(URI uri, Charset charset, byte[] body) {
    }

    /** 호스트 이름 → IP (테스트에서 바꿈) */
    @FunctionalInterface
    interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);
    private static final Set<String> READABLE_TYPES = Set.of("text/html", "application/xhtml+xml", "text/plain");

    private final WebFetchProperties properties;
    private final Resolver resolver;
    /** 처음 연결할 때 만듭니다. HttpClient는 만들자마자 전용 스레드를 띄우므로, 쓰지 않는 서버 · 테스트 컨텍스트에서는 만들지 않습니다. */
    private volatile HttpClient http;

    @Autowired
    public SafeHttpClient(WebFetchProperties properties) {
        this(properties, InetAddress::getAllByName);
    }

    SafeHttpClient(WebFetchProperties properties, Resolver resolver) {
        this.properties = properties;
        this.resolver = resolver;
    }

    private HttpClient http() {
        HttpClient client = http;
        if (client == null) {
            synchronized (this) {
                client = http;
                if (client == null) {
                    client = HttpClient.newBuilder()
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .connectTimeout(properties.connectTimeout())
                            .build();
                    http = client;
                }
            }
        }
        return client;
    }

    public Response get(String url) {
        long deadline = System.nanoTime() + properties.totalTimeout().toNanos();
        URI current = toUri(url);
        for (int hop = 0; hop <= properties.maxRedirects(); hop++) {
            checkAllowed(current);
            HttpResponse<byte[]> response = send(current, deadline);
            int status = response.statusCode();
            if (REDIRECTS.contains(status)) {
                String location = response.headers().firstValue("Location")
                        .orElseThrow(() -> new ImportStepException(ImportFailure.SOURCE_NOT_FOUND));
                current = current.resolve(toUri(location));
                continue;
            }
            if (status == 429 || status >= 500) {
                throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "HTTP " + status, null);
            }
            if (status < 200 || status >= 300) {
                throw new ImportStepException(ImportFailure.SOURCE_NOT_FOUND, "HTTP " + status, null);
            }
            String contentType = response.headers().firstValue("Content-Type").orElse("");
            if (!isReadable(contentType)) {
                throw new ImportStepException(ImportFailure.SOURCE_NOT_SUPPORTED, contentType, null);
            }
            return new Response(current, charset(contentType), response.body());
        }
        throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "이동이 너무 많음", null);
    }

    /** 연결해도 되는 주소인지. 안 되면 SOURCE_BLOCKED */
    void checkAllowed(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new ImportStepException(ImportFailure.SOURCE_BLOCKED, "scheme " + scheme, null);
        }
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443) {
            throw new ImportStepException(ImportFailure.SOURCE_BLOCKED, "port " + port, null);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank() || uri.getRawUserInfo() != null) {
            throw new ImportStepException(ImportFailure.SOURCE_BLOCKED, "host", null);
        }
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException e) {
            throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "unknown host", e);
        }
        if (addresses.length == 0) {
            throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "no address", null);
        }
        for (InetAddress address : addresses) {
            if (BlockedAddresses.isBlocked(address)) {
                throw new ImportStepException(ImportFailure.SOURCE_BLOCKED, "blocked address", null);
            }
        }
    }

    /**
     * 요청 하나를 보내고 마감 시각까지 기다립니다. 헤더는 readTimeout 안에 와야 하고, 본문은 2xx · 읽을 수 있는 형식일 때만
     * maxBytes까지 받습니다(그 밖에는 버림). 마감이 지나면 요청을 취소하고 실행 스레드를 바로 돌려줍니다.
     */
    private HttpResponse<byte[]> send(URI uri, long deadline) {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(uri)
                    .timeout(properties.readTimeout())
                    .header("User-Agent", properties.userAgent())
                    .header("Accept", "text/html,application/xhtml+xml;q=0.9,text/plain;q=0.5")
                    .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.5")
                    .GET()
                    .build();
        } catch (IllegalArgumentException e) {
            throw new ImportStepException(ImportFailure.SOURCE_NOT_FOUND, "잘못된 주소", e);
        }
        CompletableFuture<HttpResponse<byte[]>> future = http().sendAsync(request, this::bodyFor);
        long remaining = deadline - System.nanoTime();
        try {
            if (remaining <= 0) {
                throw new TimeoutException();
            }
            return future.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "시간 초과", e);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "중단됨", e);
        } catch (ExecutionException e) {
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof TooLargeException) {
                    throw new ImportStepException(ImportFailure.SOURCE_NOT_SUPPORTED, "too large", null);
                }
            }
            throw new ImportStepException(ImportFailure.SOURCE_UNREACHABLE, "연결 실패", e.getCause());
        }
    }

    /** 2xx이고 읽을 수 있는 형식이면 크기 제한을 두고 받고, 그 밖(이동 · 오류 · 다른 형식)은 본문을 버립니다. */
    private BodySubscriber<byte[]> bodyFor(ResponseInfo info) {
        int status = info.statusCode();
        String contentType = info.headers().firstValue("Content-Type").orElse("");
        if (status >= 200 && status < 300 && isReadable(contentType)) {
            return new LimitedBodySubscriber(properties.maxBytes());
        }
        return BodySubscribers.replacing(new byte[0]);
    }

    /** 받은 크기가 limit을 넘으면 받기를 멈추고 TooLargeException으로 끝냅니다. */
    static final class LimitedBodySubscriber implements BodySubscriber<byte[]> {
        private final long limit;
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private Flow.Subscription subscription;

        LimitedBodySubscriber(long limit) {
            this.limit = limit;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return result;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (result.isDone()) {
                return;
            }
            for (ByteBuffer buffer : buffers) {
                if (out.size() + (long) buffer.remaining() > limit) {
                    subscription.cancel();
                    result.completeExceptionally(new TooLargeException());
                    return;
                }
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                out.writeBytes(bytes);
            }
        }

        @Override
        public void onError(Throwable throwable) {
            result.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            result.complete(out.toByteArray());
        }
    }

    /** 본문이 maxBytes를 넘음 → 웹페이지가 아닌 것으로 봄 */
    static final class TooLargeException extends IOException {
        TooLargeException() {
            super("too large");
        }
    }

    private static boolean isReadable(String contentType) {
        String type = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        // Content-Type이 없으면 HTML로 읽어 봅니다.
        return type.isEmpty() || READABLE_TYPES.contains(type);
    }

    private static Charset charset(String contentType) {
        for (String part : contentType.split(";")) {
            String p = part.strip();
            if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) {
                try {
                    return Charset.forName(p.substring("charset=".length()).replace("\"", "").strip());
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private static URI toUri(String value) {
        try {
            return new URI(value.strip());
        } catch (URISyntaxException e) {
            throw new ImportStepException(ImportFailure.SOURCE_NOT_FOUND, "잘못된 주소", e);
        }
    }
}
